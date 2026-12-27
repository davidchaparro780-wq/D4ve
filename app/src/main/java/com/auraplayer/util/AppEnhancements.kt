package com.auraplayer.util

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.BackupCodec
import com.auraplayer.data.repository.BackupManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

private const val MAX_FALLBACK_HIGHLIGHTS = 5
private const val SAVED_VIEW_FIELD_COUNT = 5

/**
 * Modo incógnito: mientras esté activo no se guarda historial de escucha,
 * contadores de reproducción, "Más escuchadas" ni la posición de reanudación.
 */
object IncognitoMode {
    const val PREFS_NAME = "dave_app_prefs"
    const val KEY_ENABLED = "incognito_mode_enabled"

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/**
 * Guarda el contexto de reproducción actual (playlist/álbum) y el último punto
 * de reanudación para ofrecer "Continuar escuchando" dentro de listas y álbumes.
 */
object PlaybackContextStore {
    private const val PREFS_NAME = "dave_app_prefs"
    private const val KEY_TYPE = "pb_ctx_type"
    private const val KEY_ID = "pb_ctx_id"
    private const val KEY_NAME = "pb_ctx_name"

    private const val KEY_R_TYPE = "smart_resume_ctx_type"
    private const val KEY_R_ID = "smart_resume_ctx_id"
    private const val KEY_R_NAME = "smart_resume_ctx_name"
    private const val KEY_R_SONG = "smart_resume_ctx_song_id"
    private const val KEY_R_POS = "smart_resume_ctx_pos_ms"

    const val TYPE_PLAYLIST = "playlist"
    const val TYPE_ALBUM = "album"

    data class ContextInfo(val type: String, val id: String, val name: String)
    data class ResumeInfo(
        val type: String,
        val id: String,
        val name: String,
        val songId: Long,
        val posMs: Long
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun set(context: Context, type: String, id: String, name: String) {
        prefs(context).edit()
            .putString(KEY_TYPE, type)
            .putString(KEY_ID, id)
            .putString(KEY_NAME, name)
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit()
            .remove(KEY_TYPE)
            .remove(KEY_ID)
            .remove(KEY_NAME)
            .apply()
    }

    fun get(context: Context): ContextInfo? {
        val p = prefs(context)
        val type = p.getString(KEY_TYPE, null) ?: return null
        val id = p.getString(KEY_ID, null) ?: return null
        if (type.isBlank() || id.isBlank()) return null
        return ContextInfo(type, id, p.getString(KEY_NAME, "") ?: "")
    }

    /** Guarda el punto de reanudación asociado al contexto actual (si existe). */
    fun saveResume(context: Context, songId: Long, posMs: Long) {
        val ctx = get(context) ?: return
        prefs(context).edit()
            .putString(KEY_R_TYPE, ctx.type)
            .putString(KEY_R_ID, ctx.id)
            .putString(KEY_R_NAME, ctx.name)
            .putLong(KEY_R_SONG, songId)
            .putLong(KEY_R_POS, posMs.coerceAtLeast(0L))
            .apply()
    }

    fun getResume(context: Context): ResumeInfo? {
        val p = prefs(context)
        val type = p.getString(KEY_R_TYPE, null) ?: return null
        val id = p.getString(KEY_R_ID, null) ?: return null
        val songId = p.getLong(KEY_R_SONG, -1L)
        if (songId <= 0L) return null
        return ResumeInfo(
            type = type,
            id = id,
            name = p.getString(KEY_R_NAME, "") ?: "",
            songId = songId,
            posMs = p.getLong(KEY_R_POS, 0L).coerceAtLeast(0L)
        )
    }

    fun clearResume(context: Context) {
        prefs(context).edit()
            .remove(KEY_R_TYPE)
            .remove(KEY_R_ID)
            .remove(KEY_R_NAME)
            .remove(KEY_R_SONG)
            .remove(KEY_R_POS)
            .apply()
    }
}

/**
 * Listas inteligentes de la biblioteca: filtros rápidos para depurar la
 * colección (sin carátula, sin artista, añadidas este mes).
 */
object SmartLibraryFilters {
    const val INDEX_NO_COVER = 9
    const val INDEX_NO_ARTIST = 10
    const val INDEX_ADDED_THIS_MONTH = 11

    private val GENERIC_ARTISTS = setOf(
        "artista", "artista desconocido", "artist", "unknown artist", "unknown", "<unknown>", "varios artistas"
    )

    fun isMissingCover(song: MediaModel): Boolean = song.artworkUri == null

    fun isMissingArtist(song: MediaModel): Boolean {
        val artist = song.artist.trim().lowercase(Locale.ROOT)
        return artist.isBlank() || artist in GENERIC_ARTISTS
    }

    fun dateAddedMs(song: MediaModel): Long {
        if (song.dateAdded <= 0L) return 0L
        return if (song.dateAdded > 100_000_000_000L) song.dateAdded else song.dateAdded * 1000L
    }

    fun isAddedThisMonth(song: MediaModel, nowMs: Long): Boolean {
        val added = dateAddedMs(song)
        if (added <= 0L) return false
        val diff = nowMs - added
        return diff in 0..(30L * 24L * 60L * 60L * 1000L)
    }

    /** Aplica el filtro inteligente; devuelve null si el índice no es uno de ellos. */
    fun apply(index: Int, songs: List<MediaModel>, nowMs: Long = System.currentTimeMillis()): List<MediaModel>? =
        when (index) {
            INDEX_NO_COVER -> songs.filter { isMissingCover(it) }
            INDEX_NO_ARTIST -> songs.filter { isMissingArtist(it) }
            INDEX_ADDED_THIS_MONTH -> songs.filter { isAddedThisMonth(it, nowMs) }
            else -> null
        }
}

/** Cálculo puro y utilidades de limpieza de caché. */
object CacheMaintenance {
    private const val PREFS_NAME = "dave_app_prefs"
    private const val KEY_LAST_CLEAN = "cache_last_clean_ms"
    private const val MIN_INTERVAL_MS = 24L * 60L * 60L * 1000L

    fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return try {
            dir.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        } catch (_: Exception) {
            0L
        }
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            bytes < 1024L -> "$bytes B"
            mb < 1.0 -> "${"%.0f".format(Locale.US, bytes / 1024.0)} KB"
            mb < 1024.0 -> "${"%.1f".format(Locale.US, mb)} MB"
            else -> "${"%.2f".format(Locale.US, mb / 1024.0)} GB"
        }
    }

    fun shouldAutoClean(
        sizeBytes: Long,
        thresholdMb: Int,
        nowMs: Long,
        lastCleanMs: Long
    ): Boolean {
        if (thresholdMb <= 0) return false
        val limit = thresholdMb.toLong() * 1024L * 1024L
        if (sizeBytes <= limit) return false
        return nowMs - lastCleanMs >= MIN_INTERVAL_MS
    }

    fun currentCacheBytes(context: Context): Long = dirSizeBytes(context.cacheDir)

    /** Borra el contenido de cacheDir; devuelve los bytes liberados. */
    fun cleanCache(context: Context): Long {
        val dir = context.cacheDir ?: return 0L
        val before = dirSizeBytes(dir)
        try {
            dir.listFiles()?.forEach { child ->
                try {
                    child.deleteRecursively()
                } catch (e: Exception) {
                    AppLog.w("CacheMaintenance", "No se pudo borrar ${child.name}", e)
                }
            }
        } catch (e: Exception) {
            AppLog.w("CacheMaintenance", "No se pudo limpiar la caché", e)
        }
        val after = dirSizeBytes(dir)
        return (before - after).coerceAtLeast(0L)
    }

    fun shouldRunAutoClean(context: Context, thresholdMb: Int): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_CLEAN, 0L)
        val size = currentCacheBytes(context)
        if (!shouldAutoClean(size, thresholdMb, now, last)) return false
        prefs.edit().putLong(KEY_LAST_CLEAN, now).apply()
        return true
    }
}

/** Copias de seguridad automáticas locales con rotación de archivos. */
object AutoBackup {
    const val DIR_NAME = "auto_backups"
    const val KEEP = 3
    private const val PREFIX = "dave_auto_backup_"

    /** Conserva sólo las [keep] copias más recientes y devuelve las eliminadas. */
    fun rotateBackups(dir: File, keep: Int = KEEP): List<File> {
        val files = dir.listFiles { f ->
            f.isFile && f.name.startsWith(PREFIX) && f.name.endsWith(".json")
        }?.sortedByDescending { it.name }.orEmpty()
        if (files.size <= keep) return emptyList()
        val removed = mutableListOf<File>()
        files.drop(keep).forEach { f ->
            try {
                if (f.delete()) removed.add(f)
            } catch (e: Exception) {
                AppLog.w("AutoBackup", "No se pudo rotar ${f.name}", e)
            }
        }
        return removed
    }

    fun backupDir(context: Context): File = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    suspend fun runBackup(context: Context): Result<File> {
        return try {
            val snapshot = BackupManager(context).buildSnapshot()
            val content = BackupCodec.encode(snapshot)
            val dir = backupDir(context)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(dir, "$PREFIX$stamp.json")
            file.writeText(content)
            rotateBackups(dir)
            AppLog.i("AutoBackup", "Copia automática guardada: ${file.name}")
            // Si el usuario configuró una carpeta en la nube (Google Drive vía SAF), replica la copia.
            try {
                if (CloudBackup.getTreeUri(context) != null) {
                    CloudBackup.uploadContent(context, content, stamp)
                        .onFailure { AppLog.w("AutoBackup", "No se pudo replicar la copia en la nube: ${it.message}") }
                }
            } catch (e: Exception) {
                AppLog.w("AutoBackup", "Error replicando la copia en la nube", e)
            }
            Result.success(file)
        } catch (e: Exception) {
            AppLog.w("AutoBackup", "Falló la copia automática", e)
            Result.failure(e)
        }
    }

    fun latestBackup(context: Context): File? =
        backupDir(context).listFiles { f -> f.isFile && f.name.startsWith(PREFIX) && f.name.endsWith(".json") }
            ?.maxByOrNull { it.name }
}

/** "Novedades de la versión": se muestra una vez tras actualizar. */
object WhatsNew {
    const val PREFS_NAME = "dave_app_prefs"
    const val KEY_SEEN_VERSION = "whats_new_seen_version_code"

    fun shouldShow(seenVersion: Int, currentVersion: Int): Boolean =
        currentVersion > 0 && seenVersion != currentVersion

    fun lastSeen(context: Context): Int =
        prefs(context).getInt(KEY_SEEN_VERSION, 0)

    fun markSeen(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_SEEN_VERSION, versionCode).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val highlights: List<Pair<String, String>> = listOf(
        "Actualizador con manifiesto firmado" to "version.json se firma con ECDSA P-256 y la app " +
            "verifica la firma de los campos de versión, descarga y SHA-256 antes de ofrecer una actualización.",
        "Actualizaciones sin ambigüedades" to "El actualizador exige SHA-256 válido y rechaza manifiestos " +
            "sin firma o manipulados, además de validar la firma permanente del APK instalado.",
        "Calidad portable" to "La línea base de ktlint se regenera sin rutas absolutas y un test impide " +
            "reintroducir rutas no portables entre worktrees y CI.",
        "Novedades y Ajustes HUD" to "La pantalla de novedades muestra solo la versión actual con " +
            "historial plegable; Ajustes estrena buscador, secciones pegajosas, modo simple/avanzado y " +
            "tarjeta unificada de actualizaciones.",
        "Búsqueda y filtros inteligentes" to "Búsqueda agrupada por álbumes, artistas y playlists con " +
            "historial y sugerencias; command palette global; vistas guardadas en la hoja de filtros con " +
            "contador y limpiar.",
        "Ecualizador A/B y medidores" to "Curva interactiva por nodos, comparación A/B de ajustes y " +
            "medidores en vivo que respetan MotionGate.",
        "Reproductor y cola" to "Cola con asa de arrastre, deslizar para quitar con deshacer, reproducir " +
            "siguiente y selección múltiple; gestos configurables con ayuda inicial y modo enfoque.",
        "Playlists y biblioteca" to "Portada collage, contador y duración, reordenar con asa y hoja para " +
            "añadir con búsqueda y creación rápida; densidad compacta y cuadrícula de álbumes.",
        "Descargas y estado global" to "Descargas y almacenamiento agrupados por estado con reintentos; " +
            "tarjetas de estado global que se ocultan cuando todo está bien.",
        "Accesibilidad y temas" to "Skeletons HUD sin animación con movimiento reducido, alto contraste y " +
            "reducir transparencias, acento HUD limitado y controles de 48 dp con TalkBack.",
        "Tablet y widget" to "Diseño adaptable de dos paneles en tablet y plegable; widget configurable con " +
            "vista previa; tarjetas de error con Reintentar y diálogos HUD unificados.",
        "Actualizador más estricto" to "version.json rechaza hashes SHA-256 malformados, normaliza los " +
            "saltos de línea del changelog y solo acepta APKs app-release.apk o *-release.apk.",
        "Compilación Gradle verificada" to "gradlew valida siempre el SHA-256 de Gradle 8.13 y hace una " +
            "extracción limpia sin reutilizar binarios cacheados ni Gradle del sistema.",
        "Reglas de cuentas endurecidas" to "account_locks exige que el Creador no se bloquee a sí mismo, " +
            "que disabledBy coincida con su UID y que el motivo tenga entre 3 y 200 caracteres.",
        "Cuentas compatibles con reglas antiguas" to "La verificación tolera PERMISSION_DENIED al leer " +
            "account_locks y usa solo el perfil; al habilitar, un fallo al borrar el lock ya no se oculta.",
        "CI y pruebas de regresión" to "release.yml valida la versión del tag contra main, pr-check compila " +
            "APK y AAB release, y nuevos tests cubren actualizador, locks, workflows y reglas.",
        "Inhabilitar cuentas corregido" to "El Panel del Creador aplica el cambio con un plan compatible " +
            "con reglas actuales (users y account_locks), intermedias (motivo sin lock) y anteriores; refresca " +
            "el token de Firebase antes de escribir y muestra cualquier error en un diálogo visible.",
        "Android 16 y SDK 36" to "La app compila y apunta a Android 16 (compileSdk/targetSdk 36) con AGP 8.13.2 " +
            "y Gradle 8.13 verificado por SHA-256, manteniendo compatibilidad desde Android 8.0.",
        "Actualizador más seguro" to "Las descargas de actualizaciones solo aceptan HTTPS en hosts oficiales " +
            "de GitHub y páginas del proyecto; cada redirección se valida antes de seguirla y se mantienen " +
            "la verificación de SHA-256, firma y versión.",
        "CI en pull requests" to "Las solicitudes de cambio ejecutan Lint, ktlint, detekt, presupuesto de " +
            "calidad, tests debug/release y compilación; Robolectric se predescarga y cachea para evitar fallos de red.",
        "Documentación y operación" to "README, arquitectura, checklist de release, matriz de QA, plantillas " +
            "de issue/PR y un smoke test ADB best-effort que nunca borra datos ni desinstala.",
        "Calidad enfocada" to "detekt deja de duplicar la longitud de línea que ya controla ktlint, se eliminan " +
            "sugerencias redundantes de Lint y los presupuestos de calidad bajan.",
        "Menos deuda de Lint" to "Se eliminan guardas de SDK obsoletas, usos innecesarios de File.setReadable, " +
            "cadenas sin traducir y recursos de launcher heredados; la línea base de Lint se reduce " +
            "de forma significativa sin tocar las áreas protegidas.",
        "Traducciones y plurales completos" to "La interfaz inglesa cubre todas las cadenas de la app y el " +
            "chip de categoría del Hub usa plurales reales en español e inglés.",
        "Pruebas de comportamiento" to "Nuevos tests cubren el planificador de descargas, el medidor de " +
            "velocidad, el guard de espacio, la reanudación de video, los parsers LRC y de enlaces, " +
            "la lógica del Hub y el temporizador de sueño.",
        "CI y release más seguros" to "El release verifica la alineación de 16 KB del APK, conserva el " +
            "changelog curado de version.json, compila las pruebas instrumentadas y Dependabot vigila " +
            "Gradle y GitHub Actions.",
        "Detekt más enfocado" to "La configuración de detekt excluye tests de MagicNumber y permite " +
            "nombres Compose en FunctionNaming, reduciendo la línea base sin ocultar deuda de producción.",
        "Manifest y PiP endurecidos" to "Se declaran cámara y micrófono como hardware opcional, se añaden " +
            "reglas de extracción de datos, se mejora el PiP con sourceRectHint y auto-enter, y la " +
            "burbuja flotante usa recursos localizados.",
        "Deuda de Lint reducida" to "Se corrigen permisos Bluetooth, banderas de MediaMuxer, formatos con " +
            "locale explícito, estados sin autoboxing y accesos API guardados; la línea base " +
            "de Lint encoge y queda protegida.",
        "Dependencias centralizadas en el catálogo" to "Todas las dependencias de la app y del benchmark " +
            "se declaran en libs.versions.toml, sin versiones sueltas en los scripts de Gradle.",
        "Presupuesto de calidad en CI" to "Los workflows de main y release comprueban que las líneas base " +
            "de Lint, ktlint y detekt no crezcan, prohíben regresiones corregidas y ejecutan también los " +
            "tests unitarios de release en main.",
        "Pruebas y rendimiento reforzados" to "Nuevas regresiones cubren el mapeo de banderas de MediaMuxer, " +
            "las fuentes de calidad y el presupuesto de deuda; se eliminan boxeos y recolecciones " +
            "innecesarias en estados Compose.",
        "Carpetas y Artistas bajo demanda" to "El menú compacto de filtros añade accesos a Carpetas y Artistas en una vista de exploración con barra HUD de volver, sin devolver pestañas extra ni filas fijas.",
        "Historial de búsqueda y orden HUD" to "El historial de búsqueda usa chips chamferados con acciones separadas de 48 dp y borrado claro; la hoja de orden usa el estilo HUD con selección accesible para TalkBack.",
        "Tamaño de letra por pista y caché de letras" to "El reproductor recuerda el tamaño de letra entre 1,0x y 1,6x para cada canción, poda las letras caducadas de la caché y elige la mejor coincidencia por título, artista, duración y sincronía.",
        "Descargas de video más fiables" to "La cola durable conserva las descargas de video tras reiniciar, los tests cubren HTTP 200/206/416, cortes y redirecciones con servidor local, y la limpieza elimina archivos .part huérfanos.",
        "Accesibilidad y movimiento reducido" to "Las pestañas, filtros y hojas respetan MotionGate y MotionPreferences, exponen semántica de selección para TalkBack y se cubren con pruebas instrumentadas y un golden a 320 dp.",
        "Calidad de compilación y CI" to "La integración continua añade Android Lint, pruebas instrumentadas y benchmark, además de mantener los tests unitarios y la publicación verificada.",
        "Migración a SDK 36 en rama aparte" to "La migración de compileSdk y targetSdk a 36 con AGP y Gradle nuevos se prepara en una rama independiente sin afectar a main ni a la publicación.",
        "Biblioteca HUD despejada" to "La pestaña Canciones ya no muestra filas de chips de filtros ni artistas numerados: solo las pestañas Canciones, Álbumes, Playlists y Favoritos, con la lista justo debajo.",
        "Pestañas HUD chamferadas" to "Las cuatro pestañas superiores de la biblioteca usan panel #050505/#0E0E10, texto hueso, indicador rojo sangre y esquinas cortadas, sin iconos amarillos ni recortes.",
        "Filtros de biblioteca bajo demanda" to "Un icono HUD compacto junto al buscador abre un menú con filtros rápidos y artistas/álbumes reales; al cerrarlo la lista recupera todo el ancho.",
        "Videos en cola con pausa y reanudación" to "Los videos se integran en la cola de descargas con pausa, reanudación por HTTP Range, cancelación y reanudación en bloque conservando sus archivos parciales.",
        "Cola del reproductor con selección múltiple" to "La cola permite marcar varias canciones, eliminarlas de una vez, seleccionar todas y deshacer el borrado, además de persistir la cola al cerrar la app.",
        "Actualizador con velocidad ETA y Wi-Fi" to "El diálogo de actualización muestra velocidad, tiempo restante y una opción para descargar solo por Wi-Fi que pausa la descarga al perder la red.",
        "Letras más precisas y offline" to "La limpieza de títulos y artistas ignora feat, remaster, versiones en vivo, audio/video oficial y letras; la búsqueda manual rescata copias en caché sin conexión.",
        "Chips HUD y filas adaptables" to "Descubrir usa HudChip para historial y géneros, las pestañas de descargas exponen su estado de selección y las filas de descarga se adaptan a 320 dp y texto extra grande.",
        "Pruebas instrumentadas y benchmark" to "Se añade una prueba instrumentada de versión y un macrobenchmark de desplazamiento de biblioteca y cola para medir fluidez en dispositivo real.",
        "Rendimiento de descargas y biblioteca" to "La reanudación de video evita descargas duplicadas y las operaciones de cola del reproductor trabajan con índices puros y listas inmutables.",
        "Progreso visible en descargas" to "Cada descarga en curso muestra velocidad y tiempo restante estimado junto al progreso, y las pestañas offline indican su estado a TalkBack.",
        "Diálogos con semántica y región viva" to "Actualización, letras y descargas anuncian progreso y errores a TalkBack, con encabezados y estados seleccionados consistentes.",
        "Dependencias y SDK evaluados" to "Se mantiene compileSdk 35 por compatibilidad con el SDK local y se documenta la migración a SDK 36 como pendiente de integración continua.",
        "Cola de descargas en bloque" to "La biblioteca offline permite pausar y reanudar todas las descargas de audio de una vez y muestra el espacio libre disponible junto al uso actual.",
        "Actualizador cancelable" to "El diálogo de actualización permite cancelar la descarga conservando el archivo parcial para reanudarla después.",
        "Estados vacíos consistentes" to "Descubrir usa el estado vacío HUD compartido con icono y acción de reintento, y la limpieza automática de descargas usa HudNotice.",
        "Avisos de compilación limpios" to "Se elimina la condición redundante del bucle A-B del reproductor para compilar sin ese aviso.",
        "Filtros de artista sin nombres" to "Los chips de filtro por artista en la biblioteca ya no muestran nombres de artistas: se numeran con su cantidad de canciones y mantienen la combinación con álbum y búsqueda.",
        "Actualizador guiado" to "El diálogo de actualización explica paso a paso cómo activar el permiso de apps desconocidas, abre los ajustes de Android y permite reintentar la descarga sin cerrar el diálogo.",
        "Aviso de poco espacio en descargas" to "La biblioteca offline avisa antes de descargar cuando quedan menos de 300 MB libres y mantiene la cola persistente con reanudación HTTP Range y reintentos progresivos.",
        "Errores unificados con HudNotice" to "Descubrir y las letras del reproductor usan el mismo aviso HUD con acción de reintento, región viva para TalkBack y botones de 48 dp.",
        "Gestos del reproductor configurables" to "Ajustes > Gestos & Pantalla permite activar o desactivar los gestos de volumen, brillo, doble toque y deslizamiento de carátula.",
        "Dependencias de CI actualizadas" to "Los workflows usan actions/checkout v7, setup-java v6, setup-gradle v6 y upload-artifact v7 para evitar avisos de Node 20.",
        "Objetivos táctiles de 48 dp" to "Todos los botones con icono y acciones de texto de la interfaz amplían su zona táctil a 48 dp con roles y estados para TalkBack, incluidos letras, descargas, filtros y cola.",
        "Capturas golden y texto grande" to "Los tests de capturas comparan líneas base PNG del Hub y del selector de tamaño y verifican a 320 dp con escalas 1,3, 1,6 y 2,0 que no haya textos cortados.",
        "HUD compartido y contraste" to "Cabeceras, paneles chamferados, chips y estados vacíos usan primitivas HUD comunes, y los scrims oscuros garantizan contraste AAA sobre carátulas y degradados.",
        "Biblioteca con filtros combinables" to "La biblioteca filtra a la vez por artista y álbum, combina con la búsqueda y ofrece acciones directas en estados vacíos para importar música, limpiar filtros o buscar en línea.",
        "Descargas y cola más claras" to "La cola de descargas traduce errores técnicos en mensajes concretos con reintento y el reproductor muestra un estado vacío de cola con acción para volver.",
        "CI con reintentos de red" to "Los workflows reintentan con espera creciente solo ante fallos transitorios de red o HTTP 429 de Maven Central, y fallan rápido ante errores reales de compilación o tests.",
        "Tamaño de letra a tu gusto" to "Ajustes > Gestos & Pantalla ofrece Normal, Grande (120 %) y Extra grande (140 %) con vista previa en vivo, respetando el tamaño de fuente del sistema y manteniendo el mínimo legible de 12 sp.",
        "Pruebas visuales de legibilidad" to "Los tests Compose con Robolectric capturan el selector de tamaño en sus tres niveles y el Hub a 320 dp con texto Extra grande para detectar desbordes antes de publicar.",
        "Controles de letra más cómodos" to "Los botones de traducción, tamaño, copiar y compartir verso del reproductor amplían su zona táctil a 40 dp y el tamaño de letra nunca baja de 12 sp.",
        "Tipografía más legible en toda la app" to "Ningún texto de la interfaz baja de 12 sp: se agrandan etiquetas, chips, letras de canciones, descargas, reproductor, ajustes y diálogos para leerlos sin esfuerzo.",
        "Grises secundarios con contraste alto" to "Los textos secundarios Ash y Muted superan 7:1 de contraste sobre los paneles oscuros y se aclaran las ayudas de bajo contraste en diálogos y avisos.",
        "Detalles de navegación y avisos" to "La barra inferior gana altura y respiración, los botones de continuar y descartar avisos amplían su zona táctil y las cabeceras recortan con elegancia en pantallas estrechas.",
        "Servidor WiFi más resistente" to "El servidor WiFi limita cabeceras y conexiones simultáneas, rechaza métodos no permitidos y genera el código de emparejamiento con SecureRandom.",
        "Archivos con nombres seguros" to "El extractor de audio, TikTok, los estados de WhatsApp y los cortes de audio limitan la longitud y limpian caracteres peligrosos en los nombres de archivo.",
        "Cola de Soulseek estable" to "Dos resultados con la misma URL comparten un único trabajo en la cola, evitando esperas infinitas al descargar la misma pista.",
        "Servidor WiFi blindado" to "El índice escapa apóstrofos y comillas para impedir inyección HTML o JS desde títulos o artistas, manteniendo la autenticación y el límite de intentos.",
        "Bloqueo de cuenta sin carreras" to "Un error persistente en cualquiera de los dos listeners de Firestore mantiene la verificación en UNAVAILABLE hasta recibir un snapshot válido del servidor.",
        "Videos con nombres seguros" to "Los archivos de video usan el mismo saneado que el audio: sin caracteres de control, con límite de longitud y sin puntos finales problemáticos.",
        "Seguridad de cuentas" to "El bloqueo de cuenta se guarda en un registro inmutable, el acceso falla cerrado sin confirmación del servidor y App Lock usa PBKDF2 salado con migración del PIN existente.",
        "Descargas offline confiables" to "El índice de descargas se recupera desde respaldo ante corrupción, se escribe de forma atómica y protege contra borrados durante la carga inicial.",
        "Sincronización segura" to "La nube lee desde el servidor y fusiona sin sobrescribir cambios más recientes; el servidor WiFi exige autenticación, limita intentos y ya no expone el código de emparejamiento.",
        "Audio y alarmas estables" to "Los efectos temporales ya no pisan el ecualizador guardado, el bucle A-B y el karaoke comparten una sola fuente de verdad y las alarmas se reprograman tras reiniciar o cambiar la hora.",
        "Widget y actualizaciones protegidos" to "Las acciones del widget usan un receptor interno no exportado y las actualizaciones se validan por HTTPS y se guardan en preferencias privadas.",
        "Bóveda y copias más seguras" to "La bóveda usa almacenamiento interno privado con migración verificada y los respaldos limitan tamaño, descompresión y entradas ZIP.",
        "Arranque release estable" to "El reproductor se divide en secciones y estado local para mantener cada método por debajo de 255 registros, con la optimización de R8 desactivada como salvaguarda contra el VerifyError de Android 13.",
        "Hub con DataStore y respaldo" to "Fijados, recientes y última categoría del Hub viven en DataStore con migración automática desde SharedPreferences y se incluyen en la copia de seguridad.",
        "Hub más rápido y completo" to "El catálogo se memoriza, la búsqueda admite varios términos y sinónimos, los chips muestran conteos, los fijados se reordenan con pulsación larga y los recientes se pueden borrar.",
        "Pruebas visuales y rendimiento" to "Tests Compose con Robolectric generan capturas del Hub y un módulo Macrobenchmark mide arranque y desplazamiento en dispositivo.",
        "Versión centralizada y presupuesto" to "Los tests leen la versión desde Gradle, la CI publica capturas y vigila el tamaño del APK y AAB, y la tienda puede publicarse de forma interna.",
        "Accesibilidad MiniPlayer" to "Los controles del mini-reproductor amplían su zona táctil a 48 dp con roles, descripciones y estado para TalkBack.",
        "Hub accesible y reciente" to "El Hub usa objetivos táctiles de 48 dp, tipografía más legible, semántica de estado para TalkBack, herramientas recientes, última categoría recordada, búsqueda sin tildes y botón para limpiar filtros.",
        "Contraste global y movimiento" to "Se aclaran los grises secundarios de los HUD y diálogos, se añade resalte ámbar al HUD futurista y una auditoría automática verifica que todo bucle infinito pase por MotionGate.",
        "Workflows sin duplicados" to "Cada push a main ejecuta una sola validación y cada tag publica un único release con tests, APK debug/release, AAB y version.json.",
        "Texto HUD de alto contraste" to "El Hub y la Carta del Día resaltan rótulos, subtítulos, chips y estados con ámbar HUD y hueso brillante para leerse mejor sobre negro.",
        "DaVE Hub HUD Death Note" to "El Hub y la Carta del Día usan paneles chamferados oscuros, bordes rojo sangre y teal, tipografía HUD y cero neón o emojis.",
        "Carta del Día sellada" to "La carta muestra la iluminación lunar en formato HUD monospace, sello rúnico y botón de reproducción rojo sin bucles de animación.",
        "Servicio en reposo" to "En reproducción normal el servicio despierta una vez por segundo; el tick de 150 ms queda reservado para crossfade, 8D, bucle A-B y fade de sueño.",
        "Búsqueda instantánea" to "La biblioteca normaliza título, artista y álbum una sola vez por carga y reutiliza ese índice al escribir o filtrar, sin recompilar expresiones regulares.",
        "Nube sin ráfagas" to "Los cambios locales agrupan sus avisos durante 1,2 s antes de sincronizar con Firestore, evitando escrituras repetidas al mover sliders o ajustes.",
        "Reproducción sin tirones" to "La posición ya no recompone la pantalla principal ni el mini-reproductor: barra, tiempos, letra y skins se actualizan por separado.",
        "Servicio adaptativo" to "El crossfade, el 8D, el bucle A-B y el fade de sueño usan un tick fino solo cuando hacen falta; en reproducción normal el servicio baja su frecuencia.",
        "Animaciones que descansan" to "Vinilo, carátulas, partículas, ecualizadores y brillos se pausan en segundo plano, en pausa y con movimiento reducido, con dibujo diferido para no recomponer.",
        "Estadísticas en lote" to "El tiempo escuchado se acumula y se guarda cada 5 segundos o al pausar, con una sola edición de preferencias y sin crear fechas por tick.",
        "Widget y carátulas en caché" to "El widget sale sin trabajo si no está colocado y reutiliza carátulas y favoritos en caché; el ecualizador y el crossfeed ignoran valores repetidos.",
        "Lecturas y disco fuera del hilo" to "Las playlists comparten ajustes en caché, la onda de audio se extrae en segundo plano y los bucles de letras y skins leen la posición sin recomponer.",
        "Cuaderno de Reglas sin tirones" to "Las 5 reglas se calculan en segundo plano conservando el resultado anterior y la rotación de reglas remotas se detiene en segundo plano.",
        "Playlists reactivas" to "Playlists e historial usan flujos reactivos: crear, borrar o añadir canciones se refleja al instante sin sondeos ni listas obsoletas.",
        "Biblioteca más fluida" to "La pestaña de Playlists usa un único LazyColumn y se separó de MusicScreen para un scroll más suave.",
        "Radio en vivo" to "Descubre emisoras 24/7 de Radio Browser por género o búsqueda directamente desde Explorar.",
        "Intensidad del creador" to "La cuenta del creador elige Off, Suave o Completo para el sello, ojo y marco HUD en Ajustes.",
        "Splash más ágil" to "La intro se acorta a ~1,4 s y solo se reproduce en el arranque real, nunca al volver de segundo plano.",
        "Sello de creador" to "Solo para el creador: marco HUD chamferado con esquinas y rieles suaves, sello Shinigami giratorio con ojo central, barrido de escaneo y etiqueta SYS://CREATOR en el reproductor.",
        "Ojo de Shinigami ampliado" to "El creador ve un ojo gigante tenue con pupila que sigue el ritmo y parpadeo en el reproductor, la Página del Cuaderno y las Reglas.",
        "Insignia y bienvenida de creador" to "Insignia con hexágono y firma SYS://OWNER · D4VE; bienvenida diaria con anillos Shinigami expansivos y alas.",
        "Cinemáticas de creador" to "El cambio de pista y el flash de modo muestran el rótulo SYS://CREATOR solo para la cuenta del creador.",
        "Lluvia de glifos Shinigami" to "Glifos grandes y brillantes caen por seis columnas en los bordes con cabeza luminosa; en modo L son piezas de ajedrez, hexágonos teal y L.",
        "Sombra de Ryuk" to "Silueta alada con aura de humo y ojos rojos/teal luminosos que parpadean y derivan en segundo plano; respeta pausa y reduced motion.",
        "Cambio de pista cinematográfico" to "Al cambiar de canción una hoja de cuaderno gira 700 ms con borde hueso, doble tajo de tinta, glifos glitcheados y rótulo NUEVA PISTA.",
        "Flash modo L / Luz" to "Alternar modo L/Luz dispara 640 ms de franja de tinta, split cromático, hexágonos o muescas rojas, tinte de pantalla y rótulo del modo.",
        "Identidad online estable" to "Cada pista online recibe un id negativo determinista por fuente y trackId: cola, historial, letras, carátula y offsets dejan de compartir el antiguo -1.",
        "Letras con estado único" to "El reproductor y la Página del Cuaderno comparten un único ViewModel de letras: abrir el cuaderno no repite la descarga y cambiar de pista cancela cargas, búsqueda manual y traducción.",
        "Búsqueda manual recordada" to "La letra encontrada manualmente se guarda para esa pista y la traducción activada se comparte entre ambas vistas.",
        "Letras que siguen la música" to "La letra se recarga al cambiar de pista (también entre canciones online), centra la línea activa y comparte el lector LRC con la Página del Cuaderno.",
        "Reintentar y buscar letra" to "Si una pista no tiene letra, la vista principal permite reintentar la búsqueda o abrir la Página del Cuaderno para buscarla manualmente.",
        "Caché de letras sin colisiones" to "La caché y el retardo por canción usan una huella única de pista, evitando letras cruzadas y offsets compartidos entre canciones online.",
        "Velocidad estable" to "El gesto de 2x temporal vuelve a su velocidad anterior al soltar y los efectos Slowed/Nightcore ya no quedan activos entre sesiones.",
        "Crossfade sin repetir" to "El fundido entre canciones mantiene la misma velocidad en ambos reproductores y continúa la pista siguiente sin reiniciar su introducción.",
        "Reverb temporal limpio" to "La reverberación 8D que activa Slowed + Reverb se desactiva al cambiar de modo y se limpia la configuración heredada.",
        "Mini-reproductor futurista" to "HUD de vidrio con neón, anillo de progreso, doble toque para reproducir o pausar y pulsación larga para acciones rápidas.",
        "Cola arrastrable" to "Reordena la cola con el tirador vertical y guárdala como playlist local desde el botón de guardar.",
        "AutoEQ por dispositivo" to "Consulta la salida activa, aplica o vincula un preset del ecualizador a tus audífonos o DAC y decide si se aplica al conectar.",
        "Crossfade futurista" to "El selector de fundido cruzado estrena un panel HUD con onda de transición y opciones neón.",
        "Cola por contexto" to "Reproducir un álbum, lista, artista, carpeta o favoritos arma la cola solo con esa selección, sin saltar al resto de la biblioteca.",
        "Historial más limpio" to "El historial de búsqueda ya no guarda prefijos intermedios y se puede enviar desde el teclado.",
        "Mezclas del día estables" to "Las mezclas diarias se renuevan a medianoche sin cambiar a mitad del día.",
        "Reproductor deslizable" to "Cambia entre Portada, Letras y Visualizador con las pestañas o deslizando el dedo, y recuerda tu último estilo de visualizador.",
        "Cola con pestañas" to "Consulta la Cola, lo que viene Siguiente y tu Historial reciente, con opción de deshacer al vaciar la cola.",
        "Página de artista completa" to "Carátula, estadísticas, top canciones, álbumes, artistas similares y mezcla del artista en una sola vista.",
        "Mini-reproductor arrastrable" to "Nuevo asa visible y respuesta elástica al deslizar hacia arriba para abrir el reproductor completo.",
        "Continuidad total" to "Retoma la cola, el modo aleatorio, la repetición y la posición exacta por dispositivo de salida (auriculares, Bluetooth o altavoz).",
        "Cola real" to "Administra la cola desde el mini-reproductor: salta, elimina o vacía canciones sin salir de la pantalla actual.",
        "Para ti cada día" to "Mixes diarios con tus favoritos, clásicos y novedades, con historial de escuchas.",
        "Tablet y horizontal" to "Barra lateral de navegación y distribución adaptativa en pantallas anchas.",
        "Letras a tu ritmo" to "Ajusta el retardo de la letra sincronizada ±0.5 s y mírala en la pantalla bloqueada.",
        "Editor de etiquetas completo" to "Edita título, artista, álbum, género, año y carátula con autocompletado de metadatos.",
        "Listas portables" to "Exporta e importa playlists en M3U8 y XSPF, y compártelas como texto.",
        "Descargas inteligentes" to "Solo Wi-Fi, hasta 4 descargas simultáneas, reintento automático y descarga automática de favoritos.",
        "Gestos del reproductor" to "Doble toque para ±10 s, pulsación larga para 2x y desliza para cambiar de canción.",
        "Widgets a tu estilo" to "Nuevo widget 2×2 y cuatro estilos de color para los widgets de inicio.",
        "Bloqueo y modo restringido" to "Protege DaVE Player con huella o PIN y activa un modo restringido para invitados.",
        "Nube y reconocimiento" to "Copia automática en Google Drive vía SAF y reconoce la música que suena cerca.",
        "Accesibilidad" to "Texto grande opcional y descripciones accesibles en los controles principales."
    )

    data class ReleaseNotes(
        val versionName: String,
        val highlights: List<Pair<String, String>>
    )

    private fun highlightsBetween(startTitle: String, endTitle: String?): List<Pair<String, String>> {
        val from = highlights.indexOfFirst { it.first == startTitle }
        if (from < 0) return emptyList()
        val to = if (endTitle == null) {
            highlights.size
        } else {
            highlights.indexOfFirst { it.first == endTitle }.let { if (it < 0) highlights.size else it }
        }
        return if (to > from) highlights.subList(from, to) else emptyList()
    }

    /** Novedades agrupadas por versión; la primera entrada es la versión actual. */
    val releaseNotes: List<ReleaseNotes> = listOf(
        ReleaseNotes(
            "8.1.2",
            highlightsBetween("Actualizador con manifiesto firmado", "Novedades y Ajustes HUD"),
        ),
        ReleaseNotes(
            "8.1.0",
            highlightsBetween("Novedades y Ajustes HUD", "Actualizador más estricto")
        ),
        ReleaseNotes(
            "8.0.1",
            highlightsBetween("Actualizador más estricto", "Inhabilitar cuentas corregido")
        ),
        ReleaseNotes(
            "8.0.0",
            highlightsBetween("Inhabilitar cuentas corregido", "Menos deuda de Lint")
        ),
        ReleaseNotes(
            "7.7.0",
            highlightsBetween("Menos deuda de Lint", "Manifest y PiP endurecidos")
        ),
        ReleaseNotes(
            "7.6.0",
            highlightsBetween("Manifest y PiP endurecidos", "Carpetas y Artistas bajo demanda")
        ),
        ReleaseNotes(
            "7.5.x y anteriores",
            highlightsBetween("Carpetas y Artistas bajo demanda", null)
        )
    ).filter { it.highlights.isNotEmpty() }

    private fun normalizeVersion(versionName: String): String =
        versionName.trim().removePrefix("v").removePrefix("V")

    /** Solo las novedades de la versión indicada; si no hay coincidencia, las de la versión más reciente. */
    fun currentHighlights(versionName: String): List<Pair<String, String>> {
        val normalized = normalizeVersion(versionName)
        return releaseNotes.firstOrNull { normalizeVersion(it.versionName) == normalized }?.highlights
            ?: releaseNotes.firstOrNull()?.highlights
            ?: highlights.take(MAX_FALLBACK_HIGHLIGHTS)
    }

    /** Historial anterior a la versión indicada, para mostrarlo plegado. */
    fun historyFor(versionName: String): List<ReleaseNotes> {
        val normalized = normalizeVersion(versionName)
        val currentIndex = releaseNotes.indexOfFirst { normalizeVersion(it.versionName) == normalized }
        return if (currentIndex >= 0) releaseNotes.drop(currentIndex + 1) else releaseNotes.drop(1)
    }

}

/** Traduce errores técnicos a mensajes claros para el usuario. */
object FriendlyErrors {
    fun forThrowable(t: Throwable?, fallback: String = "Algo salió mal. Inténtalo de nuevo."): String = when (t) {
        is java.net.UnknownHostException, is java.net.ConnectException,
        is java.net.NoRouteToHostException -> "Sin conexión a internet. Revisa tu red e inténtalo de nuevo."
        is java.net.SocketTimeoutException -> "La conexión tardó demasiado. Inténtalo otra vez en unos segundos."
        is javax.net.ssl.SSLException -> "No se pudo establecer una conexión segura. Revisa la fecha y hora del dispositivo."
        is SecurityException -> "Permiso denegado. Concede el acceso necesario en Ajustes."
        is java.io.FileNotFoundException -> "No se encontró el archivo. Puede que se haya movido o eliminado."
        is java.io.IOException -> "Error de red o almacenamiento. Revisa la conexión e inténtalo de nuevo."
        else -> t?.message?.takeIf { it.isNotBlank() && it.length < 90 } ?: fallback
    }
}

/** Reporte de diagnóstico listo para compartir. */
object DiagnosticReport {
    fun build(context: Context, songsCount: Int = -1, extraLines: List<String> = emptyList()): String {
        val sb = StringBuilder()
        val pkg = try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (_: Exception) {
            null
        }
        val versionName = pkg?.versionName ?: "?"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkg?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            (pkg?.versionCode ?: 0).toLong()
        }
        sb.appendLine("DaVE Player — Reporte de diagnóstico")
        sb.appendLine("Versión: $versionName ($versionCode)")
        sb.appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        if (songsCount >= 0) sb.appendLine("Canciones en biblioteca: $songsCount")
        sb.appendLine("Caché actual: ${CacheMaintenance.formatBytes(CacheMaintenance.currentCacheBytes(context))}")
        val lastBackup = AutoBackup.latestBackup(context)?.let { "${it.name} (${it.length()} bytes)" } ?: "ninguna"
        sb.appendLine("Última copia automática: $lastBackup")
        sb.appendLine("Modo incógnito: ${if (IncognitoMode.isEnabled(context)) "ON" else "OFF"}")
        extraLines.forEach { sb.appendLine(it) }
        sb.appendLine("———————————————")
        sb.appendLine("Fuentes deshabilitadas (remotas): ${com.auraplayer.data.repository.SourceChainConfig.remoteDisabledSources().joinToString(", ").ifEmpty { "ninguna" }}")
        return sb.toString().trim()
    }

    fun share(context: Context, text: String) {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Diagnóstico DaVE Player")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(send, "Compartir diagnóstico").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            AppLog.w("DiagnosticReport", "No se pudo compartir el diagnóstico", e)
        }
    }
}

/**
 * Vistas guardadas de filtros de la biblioteca: combinación de filtro rápido,
 * artista, álbum y orden. Se serializa en texto plano codificado para poder
 * probar la lógica sin depender de Android.
 */
object SavedFilterViews {
    data class SavedFilterView(
        val name: String,
        val filterIndex: Int,
        val artist: String?,
        val album: String?,
        val sortMode: Int
    )

    const val MAX_VIEWS = 8
    private const val PREFS_NAME = "dave_app_prefs"
    private const val KEY_VIEWS = "library_saved_filter_views_v1"

    private fun encodeField(value: String?): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString((value ?: "").toByteArray(Charsets.UTF_8))

    private fun decodeField(value: String): String? {
        if (value.isEmpty()) return null
        return try {
            String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun encode(views: List<SavedFilterView>): String = views.take(MAX_VIEWS).joinToString("\n") { view ->
        listOf(
            encodeField(view.name),
            encodeField(view.artist),
            encodeField(view.album),
            view.filterIndex.coerceAtLeast(0).toString(),
            view.sortMode.coerceAtLeast(0).toString()
        ).joinToString("|")
    }

    fun decode(raw: String?): List<SavedFilterView> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != SAVED_VIEW_FIELD_COUNT) return@mapNotNull null
            val name = decodeField(parts[0])?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val filterIndex = parts[3].toIntOrNull() ?: return@mapNotNull null
            val sortMode = parts[4].toIntOrNull() ?: return@mapNotNull null
            SavedFilterView(
                name = name,
                filterIndex = filterIndex.coerceAtLeast(0),
                artist = decodeField(parts[1])?.takeIf { it.isNotBlank() },
                album = decodeField(parts[2])?.takeIf { it.isNotBlank() },
                sortMode = sortMode.coerceAtLeast(0)
            )
        }.take(MAX_VIEWS).toList()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): List<SavedFilterView> =
        decode(prefs(context).getString(KEY_VIEWS, null))

    fun save(context: Context, views: List<SavedFilterView>) {
        prefs(context).edit().putString(KEY_VIEWS, encode(views)).apply()
    }

    /** Añade o reemplaza una vista por nombre (sin distinguir mayúsculas) y conserva las más recientes. */
    fun upsert(views: List<SavedFilterView>, view: SavedFilterView): List<SavedFilterView> {
        val cleanName = view.name.trim()
        if (cleanName.isEmpty()) return views.take(MAX_VIEWS)
        val existingName = views.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }?.name
        val cleaned = view.copy(
            name = (existingName ?: cleanName).take(40),
            artist = view.artist?.takeIf { it.isNotBlank() },
            album = view.album?.takeIf { it.isNotBlank() },
            filterIndex = view.filterIndex.coerceAtLeast(0),
            sortMode = view.sortMode.coerceAtLeast(0)
        )
        val remaining = views.filterNot { it.name.equals(cleaned.name, ignoreCase = true) }
        return (listOf(cleaned) + remaining).take(MAX_VIEWS)
    }

    fun remove(views: List<SavedFilterView>, name: String): List<SavedFilterView> =
        views.filterNot { it.name.equals(name, ignoreCase = true) }
}
