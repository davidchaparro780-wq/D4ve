package com.auraplayer.util

/** Entrada para derivar las tarjetas de estado global de la biblioteca. */
data class GlobalStatusInput(
    val isOnline: Boolean = true,
    val isOnWifi: Boolean = true,
    val wifiOnlyDownloadsEnabled: Boolean = false,
    val syncPending: Boolean = false,
    val activeDownloads: Int = 0,
    val lowStorage: Boolean = false,
)

data class GlobalStatusCard(
    val key: String,
    val title: String,
    val message: String,
    val severity: GlobalStatusSeverity,
)

enum class GlobalStatusSeverity { INFO, WARNING, CRITICAL }

/**
 * Decide qué tarjetas de estado global deben mostrarse. Si todo está bien la
 * lista queda vacía y la UI no ocupa espacio.
 */
object GlobalStatusLogic {
    fun cards(input: GlobalStatusInput): List<GlobalStatusCard> =
        buildList {
            if (!input.isOnline) {
                add(
                    GlobalStatusCard(
                        key = "offline",
                        title = "SIN CONEXIÓN",
                        message = "Solo música local y descargas guardadas",
                        severity = GlobalStatusSeverity.WARNING,
                    ),
                )
            }
            if (input.isOnline && input.wifiOnlyDownloadsEnabled && !input.isOnWifi) {
                add(
                    GlobalStatusCard(
                        key = "wifi_only",
                        title = "SOLO WI-FI",
                        message = "Descargas en pausa hasta tener Wi-Fi",
                        severity = GlobalStatusSeverity.INFO,
                    ),
                )
            }
            if (input.activeDownloads > 0) {
                val count = input.activeDownloads
                add(
                    GlobalStatusCard(
                        key = "downloads",
                        title = "DESCARGAS ACTIVAS",
                        message = if (count == 1) "1 descarga en curso" else "$count descargas en curso",
                        severity = GlobalStatusSeverity.INFO,
                    ),
                )
            }
            if (input.syncPending) {
                add(
                    GlobalStatusCard(
                        key = "sync",
                        title = "SINCRONIZACIÓN PENDIENTE",
                        message =
                            if (input.isOnline) {
                                "Tus cambios se subirán en un momento"
                            } else {
                                "Se subirán al recuperar conexión"
                            },
                        severity = GlobalStatusSeverity.INFO,
                    ),
                )
            }
            if (input.lowStorage) {
                add(
                    GlobalStatusCard(
                        key = "storage",
                        title = "ESPACIO BAJO",
                        message = "Libera espacio para seguir descargando",
                        severity = GlobalStatusSeverity.CRITICAL,
                    ),
                )
            }
        }
}
