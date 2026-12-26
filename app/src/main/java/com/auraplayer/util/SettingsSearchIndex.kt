package com.auraplayer.util

/**
 * Índice de búsqueda de Ajustes y clasificación simple/avanzada.
 * La búsqueda normaliza tildes y mayúsculas y exige que todos los términos
 * de la consulta aparezcan en el texto indexado.
 */
object SettingsSearchIndex {
    data class Section(
        val key: String,
        val title: String,
        val simple: Boolean,
        val keywords: List<String>,
    )

    val sections: List<Section> =
        listOf(
            Section(
                key = "quick",
                title = "Acceso rápido",
                simple = true,
                keywords =
                    listOf(
                        "modo incógnito",
                        "limpieza automática de caché",
                        "copia de seguridad automática",
                        "incognito",
                        "cache",
                        "backup",
                    ),
            ),
            Section(
                key = "creator",
                title = "Experiencia de creador",
                simple = false,
                keywords = listOf("intensidad de cinemáticas", "creador", "shinigami", "cinemáticas", "motion"),
            ),
            Section(
                key = "maintenance",
                title = "Mantenimiento & datos",
                simple = false,
                keywords = listOf("limpiar caché ahora", "límite de caché automática", "compartir diagnóstico", "diagnóstico"),
            ),
            Section(
                key = "audio",
                title = "Audio & reproducción",
                simple = true,
                keywords =
                    listOf(
                        "fundido cruzado", "crossfade", "fade in", "fade out", "pausa y reanudación suave",
                        "pausar al desconectar audífonos", "reanudar al conectar audífonos",
                        "normalización de volumen", "replaygain", "omitir silencios muertos", "smart silence skip",
                        "voltear para pausar", "flip to pause", "botones de volumen", "soulseek", "p2p",
                        "autoeq automático por bluetooth", "autoeq", "ecualizador", "burbuja flotante multitarea",
                        "dynamic mini player", "burbuja",
                    ),
            ),
            Section(
                key = "library",
                title = "Biblioteca & limpieza",
                simple = false,
                keywords =
                    listOf(
                        "ocultar audios cortos", "notas de voz", "re-escanear biblioteca musical", "escanear",
                        "añadir música local", "saf", "copia de seguridad y restauración", "exportar", "restaurar",
                        "descargar / actualizar app con qr", "código qr", "qr",
                    ),
            ),
            Section(
                key = "gestures",
                title = "Gestos & pantalla",
                simple = true,
                keywords =
                    listOf(
                        "vibración háptica", "háptica", "gestos del reproductor", "gestos",
                        "mantener pantalla encendida en reproductor", "pantalla encendida",
                        "tamaño de letra", "letra en pantalla bloqueada", "lyrics", "área táctil",
                    ),
            ),
            Section(
                key = "downloads",
                title = "Descargas inteligentes",
                simple = false,
                keywords =
                    listOf(
                        "descargar solo con wi-fi",
                        "wifi",
                        "actualizaciones solo con wi-fi",
                        "descargas simultáneas",
                        "reintento automático",
                        "descargar favoritos automáticamente",
                    ),
            ),
            Section(
                key = "visual",
                title = "Interfaz & visualizador",
                simple = true,
                keywords =
                    listOf(
                        "modo l", "death note", "monocromo", "fondo dinámico adaptativo", "paleta",
                        "santuario nocturno", "color del sistema", "material you",
                        "sensibilidad del visualizador de audio", "visualizador", "estilo de los widgets",
                        "widgets", "densidad compacta", "cuadrícula de álbumes", "modo oled", "negro puro",
                        "alto contraste", "reducir transparencias", "acento hud",
                    ),
            ),
            Section(
                key = "security",
                title = "Seguridad & sistema",
                simple = false,
                keywords =
                    listOf(
                        "desbloqueo biométrico", "huella digital", "bloqueo de la app", "pin de la app",
                        "tiempo antes de pedir desbloqueo", "modo restringido", "bóveda señuelo", "decoy pin",
                        "notificaciones de nuevas versiones", "informes de cierres", "seguridad", "vault",
                    ),
            ),
            Section(
                key = "cloud",
                title = "Nube & reconocimiento",
                simple = false,
                keywords =
                    listOf(
                        "carpeta de google drive", "google drive", "nube", "subir copia ahora",
                        "restaurar última copia de la nube", "desvincular carpeta de nube",
                        "token de reconocimiento musical", "audd", "reconocer música",
                    ),
            ),
            Section(
                key = "about",
                title = "Acerca de & actualizaciones",
                simple = true,
                keywords =
                    listOf(
                        "novedades de esta versión", "novedades", "historial de versiones",
                        "buscar actualizaciones ahora", "buscar actualizaciones", "actualizar", "actualizaciones",
                        "comprobar", "acerca de", "dave player ultra", "versión", "desarrollado por david",
                        "introducción", "onboarding", "tutorial",
                    ),
            ),
        )

    private fun normalize(text: String): String = LibrarySearchLogic.normalize(text)

    fun matches(
        query: String,
        vararg fields: String,
    ): Boolean {
        val tokens = normalize(query.trim()).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        val haystack = normalize(fields.joinToString(" "))
        return tokens.all { haystack.contains(it) }
    }

    fun matchingSectionKeys(query: String): Set<String> {
        if (query.isBlank()) return emptySet()
        return sections
            .filter { section -> matches(query, section.title, section.keywords.joinToString(" ")) }
            .map { it.key }
            .toSet()
    }

    fun isSimpleSection(key: String): Boolean = sections.firstOrNull { it.key == key }?.simple == true

    fun titleFor(key: String): String = sections.firstOrNull { it.key == key }?.title ?: key
}
