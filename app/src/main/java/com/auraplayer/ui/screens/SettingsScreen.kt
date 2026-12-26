package com.auraplayer.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PictureInPictureAlt
import android.os.Build
import android.content.Intent
import com.auraplayer.data.repository.BackupManager
import com.auraplayer.ui.components.BackupLocalDialog
import com.auraplayer.ui.components.HudScreenHeader
import com.auraplayer.ui.components.SoulseekConfigDialog
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.auraplayer.ui.theme.FuturisticCutShape
import com.auraplayer.ui.theme.FuturisticHudColors
import com.auraplayer.ui.theme.hudCornerBrackets
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.audio.AuraHaptic
import com.auraplayer.audio.CrossfadeManager
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.util.SettingsSearchIndex
import com.auraplayer.data.repository.VaultManager

private val LocalSettingsSearchQuery = compositionLocalOf { "" }

@OptIn(ExperimentalFoundationApi::class)
@androidx.media3.common.util.UnstableApi
@Composable
fun SettingsScreen(
    onDismiss: () -> Unit,
    onRescanLibrary: () -> Unit,
    onCheckUpdate: () -> Unit,
    isCheckingUpdate: Boolean = false,
    appVersion: String = "2.6.0",
    onAddLocalMusic: () -> Unit = {},
    isCreator: Boolean = false
) {
    var showReports by remember { mutableStateOf(false) }
    if (showReports) com.auraplayer.diagnostics.Reports { showReports = false }
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings = remember { SettingsManager.getInstance(context) }
    val playlistManager = remember { PlaylistManager(context) }
    val crossfadeManager = remember { CrossfadeManager.getInstance(context) }
    val vaultManager = remember { VaultManager(context) }
    val creatorMotionLevel = com.auraplayer.ui.deathnote.rememberCreatorMotionLevel()

    var currentCrossfadeSec by remember { mutableIntStateOf(playlistManager.getCrossfadeSeconds()) }
    var showCrossfadeDialog by remember { mutableStateOf(false) }
    var isBiometricVaultEnabled by remember { mutableStateOf(vaultManager.isBiometricEnabled()) }

    var showShortAudioDialog by remember { mutableStateOf(false) }
    var showSensitivityDialog by remember { mutableStateOf(false) }
    val backupManager = remember { BackupManager(context) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showAppQrDialog by remember { mutableStateOf(false) }
    var showSoulseekDialog by remember { mutableStateOf(false) }
    val loudnessNormalizer = remember { com.auraplayer.audio.LoudnessNormalizerManager.getInstance(context) }
    var isLoudnessEnabled by remember { mutableStateOf(loudnessNormalizer.isEnabled) }
    val silenceTrimmer = remember { com.auraplayer.audio.SilenceTrimmerManager.getInstance(context) }
    var isSilenceTrimmerEnabled by remember { mutableStateOf(silenceTrimmer.isEnabled) }
    var isFloatingBubbleRunning by remember { mutableStateOf(com.auraplayer.service.FloatingBubbleService.isRunning) }
    val coroutineScope = rememberCoroutineScope()
    var incognitoEnabled by remember { mutableStateOf(com.auraplayer.util.IncognitoMode.isEnabled(context)) }
    var autoCleanCache by remember { mutableStateOf(settings.autoCleanCacheEnabled) }
    var cacheLimitMb by remember { mutableIntStateOf(settings.cacheLimitMb) }
    var cacheSizeLabel by remember {
        mutableStateOf(com.auraplayer.util.CacheMaintenance.formatBytes(com.auraplayer.util.CacheMaintenance.currentCacheBytes(context)))
    }
    var autoBackupEnabled by remember { mutableStateOf(settings.autoBackupEnabled) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var showWidgetConfigDialog by remember { mutableStateOf(false) }
    var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
    var simpleSettingsMode by remember { mutableStateOf(settings.settingsSimpleMode) }
    val matchingSettingsSections = remember(settingsSearchQuery) {
        com.auraplayer.util.SettingsSearchIndex.matchingSectionKeys(settingsSearchQuery)
    }
    val isSearchingSettings = settingsSearchQuery.isNotBlank()
    fun isSettingsSectionVisible(key: String): Boolean = when {
        isSearchingSettings -> key in matchingSettingsSections
        simpleSettingsMode -> com.auraplayer.util.SettingsSearchIndex.isSimpleSection(key)
        else -> true
    }
    // v7.5.0: bloqueo de app, modo restringido, nube y reconocimiento musical
    val appLockStore = remember { com.auraplayer.util.AppLockStore(context) }
    var appLockConfig by remember { mutableStateOf(appLockStore.config()) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showAuddDialog by remember { mutableStateOf(false) }
    var auddInput by remember { mutableStateOf(settings.auddToken) }
    var cloudFolderLabel by remember { mutableStateOf(com.auraplayer.util.CloudBackup.folderName(context).orEmpty()) }
    val cloudTreeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            com.auraplayer.util.CloudBackup.setTreeUri(context, uri)
            cloudFolderLabel = com.auraplayer.util.CloudBackup.folderName(context).orEmpty()
            Toast.makeText(context, "Carpeta de nube vinculada", Toast.LENGTH_SHORT).show()
        }
    }
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 700
    val horizontalScreenPadding = if (isWideScreen) 88.dp else 16.dp

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isFloatingBubbleRunning = com.auraplayer.service.FloatingBubbleService.isRunning
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(
        enabled = !showShortAudioDialog && !showSensitivityDialog && !showCrossfadeDialog && !showBackupDialog && !showSoulseekDialog && !showAppQrDialog && !showWhatsNewDialog
    ) {
        onDismiss()
    }

    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .statusBarsPadding()
        ) {
            com.auraplayer.ui.components.MysteriousAtmosphereLayer(intensity = 0.75f)
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        AuraHaptic.click(view)
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF131A2A))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                HudScreenHeader(
                    title = "Ajustes & Confort",
                    subtitle = "SYS://CONFIGURACIÓN // PREFERENCIAS",
                    modifier = Modifier.weight(1f),
                    accent = MaterialTheme.colorScheme.primary,
                    titleColor = Color.White,
                    titleFontFamily = FontFamily.Default,
                    subtitleFontFamily = FontFamily.Monospace,
                    titleLetterSpacing = 0.sp,
                    trailing = {
                        Box(
                            modifier = Modifier
                                .shadow(3.dp, RoundedCornerShape(12.dp), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF1E2840), MaterialTheme.colorScheme.surface)
                                    )
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "v$appVersion",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalScreenPadding, vertical = 4.dp)
            ) {
                OutlinedTextField(
                    value = settingsSearchQuery,
                    onValueChange = { settingsSearchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Buscar ajustes...",
                            color = Color(0xFFC5D2E0),
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (settingsSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { settingsSearchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Limpiar búsqueda de ajustes",
                                    tint = Color(0xFFC5D2E0),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Switch) {
                            AuraHaptic.click(view)
                            val next = !simpleSettingsMode
                            simpleSettingsMode = next
                            settings.updateSettingsSimpleMode(next)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .semantics {
                            contentDescription = "Modo simple de ajustes"
                            stateDescription = if (simpleSettingsMode) "Activado" else "Desactivado"
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (simpleSettingsMode) "Modo simple activado" else "Modo simple",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isSearchingSettings) {
                                "${matchingSettingsSections.size} secciones coinciden con la búsqueda"
                            } else if (simpleSettingsMode) {
                                "Solo ajustes esenciales; desactívalo para ver todas las secciones"
                            } else {
                                "Oculta secciones avanzadas para una configuración más despejada"
                            },
                            color = Color(0xFFC5D2E0),
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = simpleSettingsMode,
                        onCheckedChange = { enabled ->
                            AuraHaptic.click(view)
                            simpleSettingsMode = enabled
                            settings.updateSettingsSimpleMode(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = Color(0xFFC5D2E0),
                            uncheckedTrackColor = Color(0xFF1E293B)
                        )
                    )
                }
            }

            CompositionLocalProvider(LocalSettingsSearchQuery provides settingsSearchQuery) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = horizontalScreenPadding, end = horizontalScreenPadding, top = 8.dp, bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isSearchingSettings && matchingSettingsSections.isEmpty()) {
                    item(key = "settings_search_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Sin resultados para \"$settingsSearchQuery\"",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Prueba con otro término o limpia la búsqueda para ver todos los ajustes.",
                                color = Color(0xFFC5D2E0),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(
                                onClick = { settingsSearchQuery = "" },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Limpiar búsqueda", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                // Acceso rápido: lo que más se cambia en el día a día
                if (isSettingsSectionVisible("quick")) {
                    stickyHeader(key = "settings_header_quick") {
                        SettingsStickySectionHeader(title = "ACCESO RÁPIDO", icon = Icons.Default.Troubleshoot)
                    }
                    item(key = "settings_card_quick") {
                    SettingsGroupCard {
                        SettingsToggleRow(
                            title = "Modo incógnito",
                            subtitle = "No guarda historial, contadores ni reanudación mientras escuchas",
                            icon = Icons.Default.VisibilityOff,
                            checked = incognitoEnabled,
                            onCheckedChange = { enabled ->
                                AuraHaptic.click(view)
                                incognitoEnabled = enabled
                                com.auraplayer.util.IncognitoMode.setEnabled(context, enabled)
                                Toast.makeText(
                                    context,
                                    if (enabled) "Modo incógnito activado" else "Modo incógnito desactivado",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Limpieza automática de caché",
                            subtitle = "Borra la caché al abrir la app si supera ${cacheLimitMb} MB",
                            icon = Icons.Default.AutoDelete,
                            checked = autoCleanCache,
                            onCheckedChange = { enabled ->
                                AuraHaptic.click(view)
                                autoCleanCache = enabled
                                settings.setAutoCleanCache(enabled)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Copia de seguridad automática",
                            subtitle = "Guarda una copia local semanal (se conservan las 3 últimas)",
                            icon = Icons.Default.Backup,
                            checked = autoBackupEnabled,
                            onCheckedChange = { enabled ->
                                AuraHaptic.click(view)
                                autoBackupEnabled = enabled
                                settings.setAutoBackup(enabled)
                                if (enabled) {
                                    com.auraplayer.worker.AutoBackupWorker.schedule(context)
                                    Toast.makeText(context, "Copia automática semanal activada", Toast.LENGTH_SHORT).show()
                                } else {
                                    com.auraplayer.worker.AutoBackupWorker.cancel(context)
                                    Toast.makeText(context, "Copia automática desactivada", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    }
                }

                // Intensidad de capas exclusivas del creador (solo visible para el creador)
                if (isCreator && isSettingsSectionVisible("creator")) {
                        stickyHeader(key = "settings_header_creator") {
                            SettingsStickySectionHeader(title = "EXPERIENCIA DE CREADOR", icon = Icons.Default.Visibility)
                        }
                        item(key = "settings_card_creator") {
                        SettingsGroupCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "INTENSIDAD DE CINEMÁTICAS",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Controla el sello Shinigami, el ojo ampliado y el marco HUD del reproductor. Suave mantiene las capas estáticas; Completo activa el movimiento.",
                                    color = Color(0xFFC5D2E0),
                                    fontSize = 12.sp
                                )
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val stacked = maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.5f
                                    if (stacked) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            com.auraplayer.ui.deathnote.CreatorMotionLevel.entries.forEach { level ->
                                                CreatorMotionOption(
                                                    level = level,
                                                    selected = creatorMotionLevel == level,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    view = view,
                                                    context = context
                                                )
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            com.auraplayer.ui.deathnote.CreatorMotionLevel.entries.forEach { level ->
                                                CreatorMotionOption(
                                                    level = level,
                                                    selected = creatorMotionLevel == level,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight(),
                                                    view = view,
                                                    context = context
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }

                // Sección de mantenimiento y diagnóstico
                if (isSettingsSectionVisible("maintenance")) {
                    stickyHeader(key = "settings_header_maintenance") {
                        SettingsStickySectionHeader(title = "MANTENIMIENTO & DATOS", icon = Icons.Default.CleaningServices)
                    }
                    item(key = "settings_card_maintenance") {
                    SettingsGroupCard {
                        SettingsActionRow(
                            title = "Limpiar caché ahora",
                            subtitle = "Caché actual: $cacheSizeLabel",
                            icon = Icons.Default.CleaningServices,
                            actionText = "LIMPIAR",
                            onClick = {
                                AuraHaptic.click(view)
                                coroutineScope.launch {
                                    val freed = withContext(Dispatchers.IO) {
                                        com.auraplayer.util.CacheMaintenance.cleanCache(context)
                                    }
                                    cacheSizeLabel = com.auraplayer.util.CacheMaintenance.formatBytes(
                                        com.auraplayer.util.CacheMaintenance.currentCacheBytes(context)
                                    )
                                    Toast.makeText(
                                        context,
                                        "Caché liberada: ${com.auraplayer.util.CacheMaintenance.formatBytes(freed)}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Límite de caché automática",
                            subtitle = "Se limpia al superar este tamaño",
                            icon = Icons.Default.AutoDelete,
                            actionText = "${cacheLimitMb} MB",
                            onClick = {
                                AuraHaptic.click(view)
                                val options = listOf(100, 200, 500, 1000)
                                val next = options[(options.indexOf(cacheLimitMb).coerceAtLeast(0) + 1) % options.size]
                                cacheLimitMb = next
                                settings.setCacheLimit(next)
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Compartir diagnóstico",
                            subtitle = "Versión, dispositivo, estado de fuentes y última copia",
                            icon = Icons.Default.PrivacyTip,
                            actionText = "ENVIAR",
                            onClick = {
                                AuraHaptic.click(view)
                                val report = com.auraplayer.util.DiagnosticReport.build(
                                    context = context,
                                    songsCount = -1,
                                    extraLines = listOf("Playlists: ${runCatching { playlistManager.getPlaylists().size }.getOrDefault(0)}")
                                )
                                com.auraplayer.util.DiagnosticReport.share(context, report)
                            }
                        )
                    }
                    }
                }

                // Section 1: Audio & Reproducción
                if (isSettingsSectionVisible("audio")) {
                    stickyHeader(key = "settings_header_audio") {
                        SettingsStickySectionHeader(title = "AUDIO & REPRODUCCIÓN", icon = Icons.Default.Audiotrack)
                    }
                    item(key = "settings_card_audio") {
                    SettingsGroupCard {
                        SettingsActionRow(
                            title = "Fundido Cruzado (Crossfade)",
                            subtitle = if (currentCrossfadeSec == 0) "Desactivado (Reproducción directa)" else "Transición suave de ${currentCrossfadeSec}s entre canciones",
                            icon = Icons.Default.GraphicEq,
                            actionText = if (currentCrossfadeSec == 0) "OFF" else "${currentCrossfadeSec}s",
                            onClick = {
                                AuraHaptic.click(view)
                                showCrossfadeDialog = true
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Pausa y reanudación suave (Fade In/Out)",
                            subtitle = "Sube y baja el volumen gradualmente sin cortes bruscos",
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            checked = settings.fadePlayback,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setFadePlaybackEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Pausar al desconectar audífonos",
                            subtitle = "Detiene la música al desconectar auriculares o Bluetooth",
                            icon = Icons.Default.Headphones,
                            checked = settings.pauseOnHeadphonesDisconnect,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setPauseOnHeadphonesDisconnectEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Reanudar al conectar audífonos",
                            subtitle = "Continúa reproduciendo automáticamente al conectar audífonos",
                            icon = Icons.Default.TouchApp,
                            checked = settings.resumeOnHeadphonesConnect,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setResumeOnHeadphonesConnectEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Normalización de Volumen (ReplayGain)",
                            subtitle = "Nivela automáticamente la ganancia a -14 LUFS para evitar saltos bruscos entre canciones",
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            checked = isLoudnessEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                isLoudnessEnabled = it
                                loudnessNormalizer.isEnabled = it
                                playlistManager.setReplayGainEnabled(it)
                                com.auraplayer.audio.EqualizerManager.instance.setReplayGainEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Omitir Silencios Muertos (Smart Silence Skip)",
                            subtitle = "Salta automáticamente los silencios inaudibles al inicio y final de las canciones",
                            icon = Icons.Default.ContentCut,
                            checked = isSilenceTrimmerEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                isSilenceTrimmerEnabled = it
                                silenceTrimmer.isEnabled = it
                                silenceTrimmer.applyToActivePlayer(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Voltear para Pausar (Flip to Pause)",
                            subtitle = "Pone en pausa la música automáticamente al colocar el celular boca abajo sobre la mesa",
                            icon = Icons.Default.ScreenRotation,
                            checked = settings.flipToPause,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setFlipToPauseEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Saltar Pista con Botones de Volumen",
                            subtitle = "Mantén presionado Vol+ para siguiente canción o Vol- para anterior",
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            checked = settings.volumeLongPressSkip,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setVolumeLongPressSkipEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Soulseek P2P / API",
                            subtitle = when {
                                !settings.soulseekEnabled -> "Desactivado"
                                settings.soulseekMode == "slskd" ->"Servidor slskd · ${settings.slskdUrl}"
                                settings.soulseekUsername.isBlank() || settings.soulseekPassword.isBlank() -> "Configura tu cuenta"
                                else -> "P2P directo · ${settings.soulseekUsername}"
                            },
                            icon = Icons.Default.Audiotrack,
                            actionText = "Configurar",
                            onClick = {
                                AuraHaptic.click(view)
                                showSoulseekDialog = true
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "AutoEQ Automático por Bluetooth",
                            subtitle = "Detecta el nombre de tus audífonos, bocina o carro al conectar y aplica su ecualizador",
                            icon = Icons.Default.Headphones,
                            checked = settings.autoEqBluetooth,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setAutoEqBluetoothEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Burbuja Flotante Multitarea (Dynamic Mini Player)",
                            subtitle = "Muestra un reproductor flotante en pantalla para controlar tu música sobre cualquier app",
                            icon = Icons.Default.PictureInPictureAlt,
                            checked = isFloatingBubbleRunning,
                            onCheckedChange = { enable ->
                                AuraHaptic.click(view)
                                if (enable) {
                                    if (!android.provider.Settings.canDrawOverlays(context)) {
                                        Toast.makeText(context, "Concede el permiso para mostrar la burbuja flotante", Toast.LENGTH_LONG).show()
                                        val intent = Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:${context.packageName}")
                                        )
                                        context.startActivity(intent)
                                    } else {
                                        try {
                                            val bubbleIntent = Intent(context, com.auraplayer.service.FloatingBubbleService::class.java)
                                            context.startForegroundService(bubbleIntent)
                                            isFloatingBubbleRunning = true
                                        } catch (e: Exception) {
                                            isFloatingBubbleRunning = false
                                            Toast.makeText(context, "No se pudo iniciar la burbuja: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    val bubbleIntent = Intent(context, com.auraplayer.service.FloatingBubbleService::class.java)
                                    context.stopService(bubbleIntent)
                                    isFloatingBubbleRunning = false
                                }
                            }
                        )
                    }
                    }
                }

                // Section 2: Filtro de Biblioteca
                if (isSettingsSectionVisible("library")) {
                    stickyHeader(key = "settings_header_library") {
                        SettingsStickySectionHeader(title = "BIBLIOTECA & LIMPIEZA", icon = Icons.Default.GraphicEq)
                    }
                    item(key = "settings_card_library") {
                    SettingsGroupCard {
                        SettingsActionRow(
                            title = "Ocultar audios cortos (Notas de voz)",
                            subtitle = when (settings.hideShortAudioDurationSec) {
                                0 -> "Desactivado (mostrar todos los audios)"
                                else -> "Ocultar audios de menos de ${settings.hideShortAudioDurationSec} segundos"
                            },
                            icon = Icons.Default.Settings,
                            actionText = if (settings.hideShortAudioDurationSec == 0) "Desactivado" else "${settings.hideShortAudioDurationSec}s",
                            onClick = {
                                AuraHaptic.click(view)
                                showShortAudioDialog = true
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Re-escanear biblioteca musical",
                            subtitle = "Busca nuevas canciones descargadas o añadidas al dispositivo",
                            icon = Icons.Default.Refresh,
                            actionText = "Escanear",
                            onClick = {
                                AuraHaptic.heavy(view)
                                onRescanLibrary()
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Añadir música local (SAF)",
                            subtitle = "Selecciona archivos mp3, flac, m4a, ogg o wav sin conceder permiso global",
                            icon = Icons.Default.LibraryMusic,
                            actionText = "Añadir",
                            onClick = {
                                AuraHaptic.click(view)
                                onAddLocalMusic()
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Copia de Seguridad y Restauración",
                            subtitle = "Exporta o restaura favoritos, listas, historial y ajustes en JSON, ZIP o M3U",
                            icon = Icons.Default.Backup,
                            actionText = "Gestionar",
                            onClick = {
                                AuraHaptic.click(view)
                                showBackupDialog = true
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Descargar / Actualizar app con QR",
                            subtitle = "Comparte el enlace de GitHub Releases con un código QR",
                            icon = Icons.Default.QrCode2,
                            actionText = "Ver QR",
                            onClick = {
                                AuraHaptic.click(view)
                                showAppQrDialog = true
                            }
                        )
                    }
                    }
                }

                // Section 3: Gestos & Pantalla
                if (isSettingsSectionVisible("gestures")) {
                    stickyHeader(key = "settings_header_gestures") {
                        SettingsStickySectionHeader(title = "GESTOS & PANTALLA", icon = Icons.Default.TouchApp)
                    }
                    item(key = "settings_card_gestures") {
                    SettingsGroupCard {
                        SettingsToggleRow(
                            title = "Vibración Háptica",
                            subtitle = "Respuesta táctil suave en botones, deslizamiento y listas",
                            icon = Icons.Default.Vibration,
                            checked = settings.hapticFeedbackEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setHapticEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Gestos del reproductor",
                            subtitle = "Activa o desactiva los gestos táctiles del reproductor a pantalla completa",
                            icon = Icons.Default.TouchApp,
                            checked = settings.playerGesturesEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updatePlayerGesturesEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Gesto de volumen",
                            subtitle = "Desliza verticalmente sobre el reproductor para ajustar el volumen",
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            checked = settings.gestureVolumeEnabled && settings.playerGesturesEnabled,
                            enabled = settings.playerGesturesEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateGestureVolumeEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Gesto de brillo",
                            subtitle = "Desliza verticalmente en el lado opuesto para ajustar el brillo",
                            icon = Icons.Default.ColorLens,
                            checked = settings.gestureBrightnessEnabled && settings.playerGesturesEnabled,
                            enabled = settings.playerGesturesEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateGestureBrightnessEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Doble toque ±10 s",
                            subtitle = "Toca dos veces a izquierda o derecha para retroceder o avanzar 10 segundos",
                            icon = Icons.Default.TouchApp,
                            checked = settings.gestureDoubleTapEnabled && settings.playerGesturesEnabled,
                            enabled = settings.playerGesturesEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateGestureDoubleTapEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Deslizar carátula para cambiar pista",
                            subtitle = "Desliza horizontalmente sobre la carátula para ir a la canción anterior o siguiente",
                            icon = Icons.Default.TouchApp,
                            checked = settings.gestureSwipeTrackEnabled && settings.playerGesturesEnabled,
                            enabled = settings.playerGesturesEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateGestureSwipeTrackEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Modo enfoque del reproductor",
                            subtitle = "Oculta elementos secundarios para concentrarte en la música",
                            icon = Icons.Default.Visibility,
                            checked = settings.focusModeEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateFocusModeEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Enfoque: ocultar carátula",
                            subtitle = "Mantiene la carátula fuera de la vista mientras el modo enfoque esté activo",
                            icon = Icons.Default.Image,
                            checked = settings.focusHideArtwork,
                            enabled = settings.focusModeEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateFocusHideArtwork(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Enfoque: ocultar letras",
                            subtitle = "Quita la letra sincronizada durante el modo enfoque",
                            icon = Icons.Default.LibraryMusic,
                            checked = settings.focusHideLyrics,
                            enabled = settings.focusModeEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateFocusHideLyrics(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Enfoque: ocultar controles secundarios",
                            subtitle = "Oculta acciones extra y deja solo transporte y progreso",
                            icon = Icons.Default.Settings,
                            checked = settings.focusHideSecondaryControls,
                            enabled = settings.focusModeEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateFocusHideSecondaryControls(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Mantener pantalla encendida en reproductor",
                            subtitle = "Evita que la pantalla se bloquee mientras miras el reproductor",
                            icon = Icons.Default.ScreenLockPortrait,
                            checked = settings.keepScreenOnInPlayer,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setKeepScreenOnInPlayerEnabled(it)
                            }
                        )
                        SettingsDivider()
                        val gestureQuery = LocalSettingsSearchQuery.current
                        if (gestureQuery.isBlank() || SettingsSearchIndex.matches(gestureQuery, "tamaño de letra", "texto grande", "escala de texto")) {
                        com.auraplayer.ui.components.TextScaleSettingsCard(
                            selectedScale = settings.textScale,
                            onScaleSelected = { scale ->
                                if (scale != settings.textScale) {
                                    AuraHaptic.click(view)
                                    settings.updateTextScale(scale)
                                    Toast.makeText(
                                        context,
                                        "Tamaño de letra: ${scale.label}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                        }
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Letra en pantalla bloqueada",
                            subtitle = "Muestra la línea actual de la letra sincronizada en la pantalla de bloqueo y relojes",
                            icon = Icons.Default.Notifications,
                            checked = settings.lyricsOnLockScreen,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateLyricsOnLockScreen(it)
                            }
                        )
                    }
                    }
                }

                // Section 3.5: Descargas inteligentes
                if (isSettingsSectionVisible("downloads")) {
                    stickyHeader(key = "settings_header_downloads") {
                        SettingsStickySectionHeader(title = "DESCARGAS INTELIGENTES", icon = Icons.Default.Download)
                    }
                    item(key = "settings_card_downloads") {
                    SettingsGroupCard {
                        SettingsToggleRow(
                            title = "Descargar solo con Wi-Fi",
                            subtitle = "Las descargas quedan en pausa esperando una red Wi-Fi (no gastan datos móviles)",
                            icon = Icons.Default.Settings,
                            checked = settings.downloadWifiOnly,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateDownloadWifiOnly(it)
                                com.auraplayer.worker.DownloadQueueWorker.enqueue(context)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Actualizaciones solo con Wi-Fi",
                            subtitle = "El actualizador in-app espera una red Wi-Fi y no gasta datos móviles",
                            icon = Icons.Default.Refresh,
                            checked = settings.updateWifiOnly,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateUpdateWifiOnly(it)
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Descargas simultáneas",
                            subtitle = "Número máximo de pistas descargando al mismo tiempo (1-4)",
                            icon = Icons.Default.Download,
                            actionText = "${settings.maxConcurrentDownloads}",
                            onClick = {
                                AuraHaptic.click(view)
                                val next = if (settings.maxConcurrentDownloads >= 4) 1 else settings.maxConcurrentDownloads + 1
                                settings.updateMaxConcurrentDownloads(next)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Reintento automático",
                            subtitle = "Reintenta las descargas con error de red de forma inteligente",
                            icon = Icons.Default.Refresh,
                            checked = settings.downloadAutoRetry,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateDownloadAutoRetry(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Descargar favoritos automáticamente",
                            subtitle = "Cuando marcás un favorito en línea, se descarga solo si la red lo permite",
                            icon = Icons.Default.Favorite,
                            checked = settings.autoDownloadFavorites,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateAutoDownloadFavorites(it)
                            }
                        )
                    }
                    }
                }

                // Section 4: Visual & Visualizador
                if (isSettingsSectionVisible("visual")) {
                    stickyHeader(key = "settings_header_visual") {
                        SettingsStickySectionHeader(title = "INTERFAZ & VISUALIZADOR", icon = Icons.Default.ColorLens)
                    }
                    item(key = "settings_card_visual") {
                    SettingsGroupCard {
                        SettingsToggleRow(
                            title = "Modo L (Death Note monocromo)",
                            subtitle = "Arte en blanco y negro de alto contraste, acentos teal frío, hex visible y sin sello rojo",
                            icon = Icons.Default.Visibility,
                            checked = settings.lModeEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setLMode(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Fondo dinámico adaptativo",
                            subtitle = "Extrae los colores de la carátula para ambientar el reproductor",
                            icon = Icons.Default.ColorLens,
                            checked = settings.dynamicPaletteEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setDynamicPalette(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Densidad compacta",
                            subtitle = "Reduce el alto de las filas para ver más canciones, descargas y playlists",
                            icon = Icons.Default.Settings,
                            checked = settings.compactDensity,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateCompactDensity(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Cuadrícula de álbumes",
                            subtitle = "Muestra los álbumes en una cuadrícula en lugar del carrusel Cover Flow",
                            icon = Icons.Default.LibraryMusic,
                            checked = settings.albumGridView,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateAlbumGridView(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Modo OLED negro puro",
                            subtitle = "Usa negro #000000 en fondos y superficies para ahorrar batería en pantallas OLED",
                            icon = Icons.Default.VisibilityOff,
                            checked = settings.oledPureBlack,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateOledPureBlack(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Acento HUD limitado",
                            subtitle = "Reserva el color de acento para acciones primarias y elementos activos; el resto usa tonos neutros",
                            icon = Icons.Default.ColorLens,
                            checked = settings.limitedHudAccentEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateLimitedHudAccentEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Alto contraste",
                            subtitle = "Refuerza textos secundarios, bordes y separadores para leer mejor",
                            icon = Icons.Default.Visibility,
                            checked = settings.highContrastEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateHighContrastEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Reducir transparencias",
                            subtitle = "Sustituye fondos translúcidos por superficies sólidas de mayor legibilidad",
                            icon = Icons.Default.ColorLens,
                            checked = settings.reduceTransparencyEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.updateReduceTransparencyEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Santuario Nocturno (Auto-Misterio 20:00–06:00)",
                            subtitle = "Activa automáticamente una paleta oscura misteriosa al caer la noche",
                            icon = Icons.Default.ColorLens,
                            checked = settings.nightSanctuaryAutoTheme,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setNightSanctuaryAutoThemeEnabled(it)
                            }
                        )
                        SettingsDivider()
                        val supportsDynamicColor = android.os.Build.VERSION.SDK_INT >= 31
                        SettingsToggleRow(
                            title = "Color del sistema (Material You)",
                            subtitle = if (supportsDynamicColor) "Usa los colores de tu fondo de pantalla. Solo Android 12 o superior." else "No disponible en esta versión de Android",
                            icon = Icons.Default.ColorLens,
                            checked = settings.isDynamicColorEnabled(),
                            enabled = supportsDynamicColor,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setDynamicColorEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Sensibilidad del visualizador de audio",
                            subtitle = when (settings.visualizerSensitivity) {
                                0.6f -> "Suave (Reacción moderada)"
                                1.5f -> "Intensa (Máxima potencia)"
                                else -> "Normal (Equilibrada)"
                            },
                            icon = Icons.Default.GraphicEq,
                            actionText = when (settings.visualizerSensitivity) {
                                0.6f -> "Suave"
                                1.5f -> "Intensa"
                                else -> "Normal"
                            },
                            onClick = {
                                AuraHaptic.click(view)
                                showSensitivityDialog = true
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Estilo de los widgets",
                            subtitle = "Colores de fondo, texto y acento para los widgets de inicio",
                            icon = Icons.Default.ColorLens,
                            actionText = com.auraplayer.util.WidgetStyleLogic.styleFor(settings.widgetStyle).label.uppercase(),
                            onClick = {
                                AuraHaptic.click(view)
                                val next = com.auraplayer.util.WidgetStyleLogic.next(settings.widgetStyle)
                                settings.updateWidgetStyle(next.key)
                                com.auraplayer.widget.DaVEAppWidgetProvider.refreshAll(context)
                                Toast.makeText(context, "Widget: ${next.label}", Toast.LENGTH_SHORT).show()
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Configurar widget con vista previa",
                            subtitle = "Elige estilo, carátula y texto secundario antes de añadirlo al inicio",
                            icon = Icons.Default.ColorLens,
                            actionText = "VISTA PREVIA",
                            onClick = {
                                AuraHaptic.click(view)
                                showWidgetConfigDialog = true
                            }
                        )
                    }
                    }
                }

                // Section 5: Seguridad, Bóveda & Actualizaciones
                if (isSettingsSectionVisible("security")) {
                    stickyHeader(key = "settings_header_security") {
                        SettingsStickySectionHeader(title = "SEGURIDAD & SISTEMA", icon = Icons.Default.Security)
                    }
                    item(key = "settings_card_security") {
                    SettingsGroupCard {
                        SettingsToggleRow(
                            title = "Desbloqueo Biométrico (Huella Digital)",
                            subtitle = "Acceso instantáneo a tu bóveda con lector de huella o biometría",
                            icon = Icons.Default.Fingerprint,
                            checked = isBiometricVaultEnabled,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                vaultManager.setBiometricEnabled(it)
                                isBiometricVaultEnabled = it
                                Toast.makeText(
                                    context,
                                    if (it) "Huella digital habilitada para la Bóveda" else "Huella digital deshabilitada",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Bloqueo de la app",
                            subtitle = if (appLockConfig.enabled) "Protegida con huella o PIN al abrir y volver tras el tiempo de espera" else "Pide huella o PIN para entrar en DaVE Player",
                            icon = Icons.Default.Lock,
                            checked = appLockConfig.enabled,
                            onCheckedChange = { enabled ->
                                AuraHaptic.click(view)
                                if (enabled) {
                                    pinInput = ""
                                    pinConfirm = ""
                                    pinError = null
                                    showPinDialog = true
                                } else {
                                    appLockStore.setEnabled(false)
                                    appLockStore.clearBackground()
                                    appLockConfig = appLockStore.config()
                                    Toast.makeText(context, "Bloqueo de la app desactivado", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "PIN de la app",
                            subtitle = if (appLockConfig.hasCredential) "PIN configurado (4-8 dígitos, guardado cifrado)" else "Sin PIN configurado: crea uno de 4 a 8 dígitos",
                            icon = Icons.Default.Lock,
                            actionText = if (appLockConfig.hasCredential) "CAMBIAR" else "CREAR",
                            onClick = {
                                AuraHaptic.click(view)
                                pinInput = ""
                                pinConfirm = ""
                                pinError = null
                                showPinDialog = true
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Tiempo antes de pedir desbloqueo",
                            subtitle = "Cuánto puede estar DaVE en segundo plano antes de volver a pedir acceso",
                            icon = Icons.Default.ScreenLockPortrait,
                            actionText = when (appLockConfig.timeoutSec) {
                                0 -> "AL INSTANTE"
                                15 -> "15 SEG"
                                30 -> "30 SEG"
                                60 -> "1 MIN"
                                300 -> "5 MIN"
                                else -> "${appLockConfig.timeoutSec} S"
                            },
                            onClick = {
                                AuraHaptic.click(view)
                                val options = listOf(0, 15, 30, 60, 300)
                                val next = options[(options.indexOf(appLockConfig.timeoutSec).coerceAtLeast(0) + 1) % options.size]
                                appLockStore.setTimeoutSec(next)
                                appLockConfig = appLockStore.config()
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Modo restringido",
                            subtitle = "Solo Biblioteca y Videos: oculta Explorar, Ecualizador, Descargas, Bóveda y las acciones de borrar o editar",
                            icon = Icons.Default.Shield,
                            checked = appLockConfig.restrictedMode,
                            onCheckedChange = { enabled ->
                                AuraHaptic.click(view)
                                appLockStore.setRestrictedMode(enabled)
                                appLockConfig = appLockStore.config()
                                Toast.makeText(
                                    context,
                                    if (enabled) "Modo restringido activado" else "Modo restringido desactivado",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Bóveda Señuelo (Decoy PIN)",
                            subtitle = "Una bóveda camuflada vacía se abre con el PIN señuelo que configures en la bóveda",
                            icon = Icons.Default.Shield,
                            actionText = "Configurar en Bóveda",
                            onClick = {
                                AuraHaptic.click(view)
                                Toast.makeText(
                                    context,
                                    "Configura tu PIN señuelo dentro de la Bóveda. No hay un PIN 0000 predeterminado.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            title = "Notificaciones de nuevas versiones",
                            subtitle = "Recibe una alerta en el celular cuando salga una nueva actualización de DaVE",
                            icon = Icons.Default.Notifications,
                            checked = settings.notifyUpdates,
                            onCheckedChange = {
                                AuraHaptic.click(view)
                                settings.setNotifyUpdatesEnabled(it)
                            }
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Informes de cierres",
                            subtitle = "Revisar, compartir o borrar los últimos cinco informes locales",
                            icon = Icons.Default.Info,
                            actionText = "Abrir",
                            onClick = { showReports = true }
                        )
                    }
                    }
                }

                // Section 5.5: Nube y reconocimiento musical
                if (isSettingsSectionVisible("cloud")) {
                    stickyHeader(key = "settings_header_cloud") {
                        SettingsStickySectionHeader(title = "NUBE & RECONOCIMIENTO", icon = Icons.Default.Backup)
                    }
                    item(key = "settings_card_cloud") {
                    SettingsGroupCard {
                        SettingsActionRow(
                            title = "Carpeta de Google Drive / nube",
                            subtitle = if (cloudFolderLabel.isBlank()) "Elige una carpeta para replicar tus copias de seguridad (funciona con Google Drive, Drive local y otros proveedores)" else "Carpeta vinculada: $cloudFolderLabel",
                            icon = Icons.Default.Backup,
                            actionText = if (cloudFolderLabel.isBlank()) "ELEGIR" else "CAMBIAR",
                            onClick = {
                                AuraHaptic.click(view)
                                cloudTreeLauncher.launch(null)
                            }
                        )
                        if (cloudFolderLabel.isNotBlank()) {
                            SettingsDivider()
                            SettingsActionRow(
                                title = "Subir copia ahora",
                                subtitle = "Guarda una copia JSON en la nube y conserva las 5 más recientes",
                                icon = Icons.Default.Backup,
                                actionText = "SUBIR",
                                onClick = {
                                    AuraHaptic.click(view)
                                    coroutineScope.launch {
                                        val result = com.auraplayer.util.CloudBackup.uploadCurrent(context, backupManager)
                                        Toast.makeText(
                                            context,
                                            result.fold(
                                                onSuccess = { "Copia subida a la nube: $it" },
                                                onFailure = { "No se pudo subir: ${it.message}" }
                                            ),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = "Restaurar última copia de la nube",
                                subtitle = "Importa la copia más reciente de la carpeta vinculada",
                                icon = Icons.Default.Refresh,
                                actionText = "RESTAURAR",
                                onClick = {
                                    AuraHaptic.click(view)
                                    coroutineScope.launch {
                                        val result = com.auraplayer.util.CloudBackup.restoreLatest(context, backupManager)
                                        Toast.makeText(
                                            context,
                                            result.fold(
                                                onSuccess = { it.toMessage() },
                                                onFailure = { "No se pudo restaurar: ${it.message}" }
                                            ),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = "Desvincular carpeta de nube",
                                subtitle = "Deja de subir copias automáticamente a esa carpeta",
                                icon = Icons.Default.AutoDelete,
                                actionText = "QUITAR",
                                onClick = {
                                    AuraHaptic.click(view)
                                    com.auraplayer.util.CloudBackup.clearTreeUri(context)
                                    cloudFolderLabel = ""
                                    Toast.makeText(context, "Carpeta de nube desvinculada", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                        SettingsDivider()
                        SettingsActionRow(
                            title = "Token de reconocimiento musical (AudD)",
                            subtitle = if (settings.auddToken.isBlank()) "Necesario para el botón «Reconocer música» de Explorar" else "Token configurado: listo para reconocer canciones",
                            icon = Icons.Default.LibraryMusic,
                            actionText = if (settings.auddToken.isBlank()) "CONFIGURAR" else "CAMBIAR",
                            onClick = {
                                AuraHaptic.click(view)
                                auddInput = settings.auddToken
                                showAuddDialog = true
                            }
                        )
                    }
                    }
                }

                // Sección unificada: Acerca de, novedades y actualizaciones
                if (isSettingsSectionVisible("about")) {
                    stickyHeader(key = "settings_header_about") {
                        SettingsStickySectionHeader(title = "ACERCA DE & ACTUALIZACIONES", icon = Icons.Default.Info)
                    }
                    item(key = "settings_card_about") {
                        val aboutQuery = LocalSettingsSearchQuery.current
                        val showAppIdentity = aboutQuery.isBlank() || SettingsSearchIndex.matches(
                            aboutQuery,
                            "DaVE Player Ultra",
                            "Versión $appVersion",
                            "Desarrollado por David",
                            "Reproductor de música de alta fidelidad"
                        )
                        SettingsGroupCard {
                            SettingsActionRow(
                                title = "Novedades de esta versión",
                                subtitle = "Lo nuevo en DaVE $appVersion, con historial de versiones plegable",
                                icon = Icons.Default.NewReleases,
                                actionText = "VER",
                                onClick = {
                                    AuraHaptic.click(view)
                                    showWhatsNewDialog = true
                                }
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = "Buscar actualizaciones ahora",
                                subtitle = "Comprobar si hay una nueva versión disponible en GitHub",
                                icon = Icons.Default.SystemUpdate,
                                actionText = if (isCheckingUpdate) "Buscando..." else "Comprobar",
                                isLoading = isCheckingUpdate,
                                onClick = {
                                    AuraHaptic.heavy(view)
                                    onCheckUpdate()
                                }
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                title = "Ver introducción de nuevo",
                                subtitle = "Vuelve a mostrar el tutorial corto de bienvenida al reiniciar la app",
                                icon = Icons.Default.Info,
                                actionText = "REPETIR",
                                onClick = {
                                    AuraHaptic.click(view)
                                    context.getSharedPreferences("dave_app_prefs", android.content.Context.MODE_PRIVATE)
                                        .edit()
                                        .remove("onboarding_tour_done")
                                        .apply()
                                    Toast.makeText(
                                        context,
                                        "La introducción se mostrará al reiniciar DaVE Player",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )
                            if (showAppIdentity) {
                                SettingsDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(MaterialTheme.colorScheme.primary, Color(0xFF8B5CF6))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "D",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 22.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "DaVE Player Ultra",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            text = "Versión $appVersion • Desarrollado por David",
                                            color = Color(0xFFC5D2E0),
                                            fontSize = 12.sp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Reproductor de música de alta fidelidad con visualizador de audio FFT en tiempo real, síntesis acústica de relajación y motor sensorial táctil.",
                                            color = Color(0xFFA9BEE3),
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
            }
        }
        }
    }

    // Modal para seleccionar tiempo de filtro de audios cortos
    if (showShortAudioDialog) {
        val options = listOf(
            0 to "Desactivado (mostrar todo)",
            30 to "Ocultar audios < 30 segundos (Recomendado)",
            45 to "Ocultar audios < 45 segundos",
            60 to "Ocultar audios < 60 segundos",
            90 to "Ocultar audios < 90 segundos"
        )

        AlertDialog(
            onDismissRequest = { showShortAudioDialog = false },
            title = {
                Text(
                    text = "Ocultar audios cortos",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Filtra notas de voz de WhatsApp, audios de mensajería y tonos breves para dejar tu biblioteca musical limpia:",
                        color = Color(0xFFC5D2E0),
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    options.forEach { (sec, label) ->
                        val isSelected = settings.hideShortAudioDurationSec == sec
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (isSelected) 4.dp else 1.5.dp, RoundedCornerShape(12.dp), spotColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else Color.Black)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        if (isSelected) listOf(Color(0xFF1E2840), MaterialTheme.colorScheme.surface)
                                        else listOf(Color(0xFF161C2C), Color(0xFF0D111A))
                                    )
                                )
                                .clickable {
                                    AuraHaptic.click(view)
                                    settings.setHideShortAudioSec(sec)
                                    showShortAudioDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShortAudioDialog = false }) {
                    Text("Cerrar", color = MaterialTheme.colorScheme.primary)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        )
    }

    // Modal para seleccionar sensibilidad del visualizador
    if (showSensitivityDialog) {
        val options = listOf(
            0.6f to "Suave (Movimiento relajado)",
            1.0f to "Normal (Respuesta equilibrada)",
            1.5f to "Intensa (Máxima potencia reactiva)"
        )

        AlertDialog(
            onDismissRequest = { showSensitivityDialog = false },
            title = {
                Text(
                    text = "Sensibilidad del Visualizador",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (value, label) ->
                        val isSelected = settings.visualizerSensitivity == value
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (isSelected) 4.dp else 1.5.dp, RoundedCornerShape(12.dp), spotColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else Color.Black)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        if (isSelected) listOf(Color(0xFF1E2840), MaterialTheme.colorScheme.surface)
                                        else listOf(Color(0xFF161C2C), Color(0xFF0D111A))
                                    )
                                )
                                .clickable {
                                    AuraHaptic.click(view)
                                    settings.setVisualizerSensitivityValue(value)
                                    showSensitivityDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSensitivityDialog = false }) {
                    Text("Cerrar", color = MaterialTheme.colorScheme.primary)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        )
    }

    // Modal futurista para seleccionar tiempo de Crossfade (Fundido Cruzado)
    if (showCrossfadeDialog) {
        val crossfadeOptions = listOf(
            0 to "Desactivado (Gapless activo)",
            1 to "1 segundo (Recomendado)",
            2 to "2 segundos (Transición suave)",
            3 to "3 segundos (Fundido máximo)"
        )

        AlertDialog(
            onDismissRequest = { showCrossfadeDialog = false },
            containerColor = FuturisticHudColors.Void,
            shape = RoundedCornerShape(22.dp),
            title = {
                Column {
                    Text(
                        text = "MOTOR DE TRANSICIÓN // CROSSFADE",
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = FuturisticHudColors.Cyan
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Fundido Cruzado",
                        color = FuturisticHudColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Onda de transición estilo HUD
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(FuturisticCutShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        FuturisticHudColors.Cyan.copy(alpha = 0.16f),
                                        FuturisticHudColors.Violet.copy(alpha = 0.14f),
                                        FuturisticHudColors.Magenta.copy(alpha = 0.12f)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                FuturisticHudColors.Cyan.copy(alpha = 0.3f),
                                FuturisticCutShape
                            )
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val waveHeights = listOf(10, 18, 28, 16, 34, 22, 38, 24, 30, 18, 24, 14, 8)
                        waveHeights.forEachIndexed { idx, h ->
                            val barColor = when {
                                idx < waveHeights.size / 3 -> FuturisticHudColors.Cyan
                                idx < (waveHeights.size * 2) / 3 -> FuturisticHudColors.Violet
                                else -> FuturisticHudColors.Magenta
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((h * 0.9f).dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(barColor.copy(alpha = 0.85f))
                            )
                        }
                    }
                    crossfadeOptions.forEach { (seconds, label) ->
                        val isSelected = currentCrossfadeSec == seconds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    if (isSelected) 6.dp else 1.5.dp,
                                    FuturisticCutShape,
                                    spotColor = if (isSelected) FuturisticHudColors.Cyan.copy(alpha = 0.45f) else Color.Black
                                )
                                .clip(FuturisticCutShape)
                                .background(
                                    Brush.horizontalGradient(
                                        if (isSelected) listOf(
                                            FuturisticHudColors.Cyan.copy(alpha = 0.22f),
                                            FuturisticHudColors.Violet.copy(alpha = 0.18f),
                                            Color(0xFF081020)
                                        )
                                        else listOf(Color(0xFF0B1428), Color(0xFF070C1A))
                                    )
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) {
                                        Brush.linearGradient(
                                            listOf(FuturisticHudColors.Cyan, FuturisticHudColors.Violet)
                                        )
                                    } else {
                                        Brush.linearGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.08f),
                                                Color.White.copy(alpha = 0.03f)
                                            )
                                        )
                                    },
                                    FuturisticCutShape
                                )
                                .hudCornerBrackets(
                                    color = if (isSelected) FuturisticHudColors.Cyan else Color.Transparent,
                                    length = 8.dp,
                                    strokeWidth = 1.dp
                                )
                                .clickable {
                                    AuraHaptic.click(view)
                                    currentCrossfadeSec = seconds
                                    playlistManager.setCrossfadeSeconds(seconds)
                                    crossfadeManager.crossfadeSeconds = seconds
                                    crossfadeManager.isCrossfadeEnabled = seconds > 0
                                    showCrossfadeDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) FuturisticHudColors.Cyan else FuturisticHudColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = FuturisticHudColors.Cyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCrossfadeDialog = false }) {
                    Text("Cerrar", color = FuturisticHudColors.Cyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showBackupDialog) {
        BackupLocalDialog(
            backupManager = backupManager,
            onDismiss = { showBackupDialog = false }
        )
    }

    if (showSoulseekDialog) {
        SoulseekConfigDialog(
            onDismiss = { showSoulseekDialog = false }
        )
    }

    if (showAppQrDialog) {
        com.auraplayer.ui.components.AppUpdateQrDialog(
            onDismiss = { showAppQrDialog = false }
        )
    }

    if (showWidgetConfigDialog) {
        com.auraplayer.ui.components.WidgetConfigDialog(
            settings = settings,
            onDismiss = { showWidgetConfigDialog = false }
        )
    }

    if (showWhatsNewDialog) {
        com.auraplayer.ui.components.WhatsNewDialog(
            versionName = appVersion,
            onDismiss = { showWhatsNewDialog = false }
        )
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("PIN de bloqueo de la app", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Elige un PIN de 4 a 8 dígitos. También podrás usar tu huella si está disponible.",
                        color = Color(0xFFC5D2E0),
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { value ->
                            pinInput = value.filter { it.isDigit() }.take(8)
                            pinError = null
                        },
                        label = { Text("PIN nuevo") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinConfirm,
                        onValueChange = { value ->
                            pinConfirm = value.filter { it.isDigit() }.take(8)
                            pinError = null
                        },
                        label = { Text("Repite el PIN") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(pinError ?: "", color = Color(0xFFF87171), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        !com.auraplayer.util.AppLockLogic.isValidPin(pinInput) ->
                            pinError = "El PIN debe tener entre 4 y 8 dígitos."
                        pinInput != pinConfirm ->
                            pinError = "Los PIN no coinciden."
                        else -> {
                            appLockStore.setPin(pinInput)
                            appLockStore.setEnabled(true)
                            appLockConfig = appLockStore.config()
                            pinInput = ""
                            pinConfirm = ""
                            showPinDialog = false
                            Toast.makeText(context, "Bloqueo de la app activado con PIN", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text("Guardar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Cancelar", color = Color(0xFFC5D2E0))
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showAuddDialog) {
        AlertDialog(
            onDismissRequest = { showAuddDialog = false },
            title = { Text("Token de AudD", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pega aquí tu API token de audd.io. Se guarda solo en este dispositivo y se usa para reconocer la música que suena cerca.",
                        color = Color(0xFFC5D2E0),
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = auddInput,
                        onValueChange = { auddInput = it.trim() },
                        label = { Text("API token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.updateAuddToken(auddInput)
                    showAuddDialog = false
                    Toast.makeText(
                        context,
                        if (auddInput.isBlank()) "Token eliminado" else "Token guardado",
                        Toast.LENGTH_SHORT
                    ).show()
                }) {
                    Text("Guardar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAuddDialog = false }) {
                    Text("Cancelar", color = Color(0xFFC5D2E0))
                }
            },
            containerColor = Color(0xFF101422),
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
private fun SettingsStickySectionHeader(title: String, icon: ImageVector) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 6.dp, bottom = 6.dp)
    ) {
        SettingsSectionHeader(title = title, icon = icon)
    }
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    Row(
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(
                alpha = if (com.auraplayer.ui.theme.LocalReduceTransparency.current) 1f else 0.92f
            )
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                )
            )
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun CreatorMotionOption(
    level: com.auraplayer.ui.deathnote.CreatorMotionLevel,
    selected: Boolean,
    modifier: Modifier,
    view: android.view.View,
    context: android.content.Context
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                else Color(0xFF1E293B).copy(alpha = 0.7f)
            )
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF334155),
                shape = shape
            )
            .semantics {
                role = Role.RadioButton
                contentDescription = "${level.displayName}: ${level.summary}"
                stateDescription = if (selected) "Seleccionado" else "No seleccionado"
            }
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    AuraHaptic.click(view)
                    com.auraplayer.ui.deathnote.CreatorMotionPreferences.setLevel(context, level)
                }
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = level.displayName.uppercase(),
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = level.summary,
            color = Color(0xFFC5D2E0),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 3
        )
    }
}

@Composable
private fun SettingsDivider() {
    if (LocalSettingsSearchQuery.current.isNotBlank()) return
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        thickness = 0.8.dp,
        color = Color(0xFF1E293B).copy(alpha = 0.8f)
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val settingsQuery = LocalSettingsSearchQuery.current
    if (settingsQuery.isNotBlank() && !SettingsSearchIndex.matches(settingsQuery, title, subtitle)) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E293B).copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else Color(0xFFC5D2E0),
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = Color(0xFFC5D2E0),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = Color(0xFFC5D2E0),
                uncheckedTrackColor = Color(0xFF1E293B)
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    actionText: String,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    val settingsQuery = LocalSettingsSearchQuery.current
    if (settingsQuery.isNotBlank() && !SettingsSearchIndex.matches(settingsQuery, title, subtitle)) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E293B).copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = Color(0xFFC5D2E0),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .shadow(3.dp, RoundedCornerShape(10.dp), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1E2840), MaterialTheme.colorScheme.surface)
                    )
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = actionText,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
