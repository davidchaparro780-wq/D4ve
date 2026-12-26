@file:Suppress("FunctionName")

package com.auraplayer.ui.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auraplayer.data.repository.DownloadEngine
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.DownloadStorageGuard
import com.auraplayer.data.repository.PendingSyncTracker
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.data.repository.UserManager
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.util.GlobalStatusCard
import com.auraplayer.util.GlobalStatusInput
import com.auraplayer.util.GlobalStatusLogic
import com.auraplayer.util.GlobalStatusSeverity
import com.auraplayer.util.NetworkStateLogic

/** Observa online/Wi-Fi con NetworkCallback y actualiza el estado en vivo. */
@Composable
fun rememberNetworkStatus(): Pair<Boolean, Boolean> {
    val context = androidx.compose.ui.platform.LocalContext.current
    var status by remember {
        mutableStateOf(NetworkStateLogic.isOnline(context) to NetworkStateLogic.isOnWifi(context))
    }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                private fun refresh(network: Network? = null) {
                    val n = network ?: cm?.activeNetwork
                    val caps = n?.let { cm?.getNetworkCapabilities(it) }
                    val online =
                        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true ||
                            NetworkStateLogic.isOnline(context)
                    val wifi =
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true ||
                            NetworkStateLogic.isOnWifi(context)
                    status = online to wifi
                }

                override fun onAvailable(network: Network) {
                    refresh(network)
                }

                override fun onLost(network: Network) {
                    refresh()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    refresh(network)
                }
            }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }
    return status
}

/**
 * Franja de tarjetas de estado global. No se pinta nada si la lista está vacía,
 * de modo que desaparece por completo cuando todo funciona con normalidad.
 */
@Composable
fun GlobalStatusCards(
    cards: List<GlobalStatusCard>,
    modifier: Modifier = Modifier,
) {
    if (cards.isEmpty()) return
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(cards, key = { it.key }) { card ->
            val accent =
                when (card.severity) {
                    GlobalStatusSeverity.CRITICAL -> DeathNoteColors.BloodRed
                    GlobalStatusSeverity.WARNING -> DeathNoteColors.Highlight
                    GlobalStatusSeverity.INFO -> DeathNoteColors.ColdTeal
                }
            val icon =
                when (card.key) {
                    "offline" -> Icons.Default.CloudOff
                    "wifi_only" -> Icons.Default.Wifi
                    "downloads" -> Icons.Default.Download
                    "sync" -> Icons.Default.CloudSync
                    else -> Icons.Default.Storage
                }
            HudPanel(
                modifier =
                    Modifier
                        .semantics {
                            contentDescription = "${card.title}: ${card.message}"
                        },
                borderColor = accent.copy(alpha = 0.55f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusIcon(icon = icon, accent = accent)
                    Spacer(modifier = Modifier.width(9.dp))
                    androidx.compose.foundation.layout.Column(modifier = Modifier.width(210.dp)) {
                        Text(
                            text = "// ${card.title}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = card.message,
                            fontSize = 12.sp,
                            color = DeathNoteColors.Bone,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(
    icon: ImageVector,
    accent: Color,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier =
            Modifier
                .size(22.dp)
                .padding(1.dp),
    )
}

/**
 * Conecta los estados de red, descargas, sincronización y almacenamiento con
 * las tarjetas globales. Si todo está correcto no se dibuja nada.
 */
@Composable
fun GlobalStatusCardsHost(
    settings: SettingsManager,
    userManager: UserManager,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val engine = remember(context) { DownloadEngine.getInstance(context) }
    val downloadStates by engine.downloadStates.collectAsStateWithLifecycle()
    val offlineRecords by engine.offlineRecords.collectAsStateWithLifecycle()
    val (deviceOnline, deviceWifi) = rememberNetworkStatus()
    val pendingCloudSync by PendingSyncTracker.pending.collectAsStateWithLifecycle()
    val activeDownloads =
        remember(downloadStates) {
            downloadStates.values.count {
                it is DownloadStatus.Downloading || it is DownloadStatus.Tagging
            }
        }
    val lowStorage =
        remember(offlineRecords.size, activeDownloads) {
            DownloadStorageGuard.isLowSpace(DownloadStorageGuard.freeSpaceBytes(context))
        }
    val activeCloudUser = userManager.currentUser
    val cards =
        GlobalStatusLogic.cards(
            GlobalStatusInput(
                isOnline = deviceOnline,
                isOnWifi = deviceWifi,
                wifiOnlyDownloadsEnabled = settings.downloadWifiOnly,
                syncPending =
                    activeCloudUser != null && !activeCloudUser.isGuest &&
                        activeCloudUser.uid.isNotBlank() && pendingCloudSync,
                activeDownloads = activeDownloads,
                lowStorage = lowStorage,
            ),
        )
    GlobalStatusCards(cards = cards, modifier = modifier)
}
