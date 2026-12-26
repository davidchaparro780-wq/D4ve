package com.auraplayer.ui.screens

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.audio.AudioEffectsGating
import com.auraplayer.audio.EqualizerManager
import com.auraplayer.audio.HeadphoneManager
import com.auraplayer.audio.RealtimeVisualizerManager
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.data.repository.SettingsManager
import com.auraplayer.ui.theme.FuturisticCutShape
import com.auraplayer.ui.theme.FuturisticHudColors
import com.auraplayer.ui.theme.hudCornerBrackets
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteTitleFamily
import com.auraplayer.ui.deathnote.deathNoteChamferPanel
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private const val METER_TICK_MS = 70L

@Composable
fun EqualizerScreen(
    playlistManager: PlaylistManager,
    currentAccent: String,
    onAccentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val eqManager = remember { EqualizerManager.instance }
    var isEqEnabled by remember { mutableStateOf(eqManager.isEnabled) }
    var selectedPreset by remember { mutableIntStateOf(eqManager.currentPresetIndex) }
    var selectedProfile by remember { mutableIntStateOf(eqManager.currentProfileIndex) }
    val presets = listOf(
        "Aura Flat","Cyber Bass","Vocal Glow","Neon Pop",
        "Rock Velvet","Lo-Fi Lounge","Electronic","Audiófilo Hi-Fi",
        "AirPods Pro","Sony 1000XM","Galaxy Buds","JBL Bass Tune","IEM Monitor KZ",
        "Beats Studio","Sennheiser HD","Altavoz BT Party","Moondrop Harman","Audio-Technica M50x"
    )

    val deviceProfiles = listOf(
        "In-Ear Earbuds",
        "Over-Ear Bass",
        "Car Audio",
        "Studio Flat",
        "Altavoz Móvil"
    )

    val bandFrequencies = EqualizerManager.TEN_BAND_FREQUENCIES
    val bandLevels = remember {
        mutableStateListOf<Float>().apply {
            for (i in 0 until 10) add(eqManager.bandLevels[i])
        }
    }

    var bassBoost by remember { mutableFloatStateOf(eqManager.bassStrength / 10f) }
    var virtualizer by remember { mutableFloatStateOf(eqManager.virtualizerStrength / 10f) }
    var loudness by remember { mutableFloatStateOf(eqManager.loudnessGain / 10f) }
    var abState by remember { mutableStateOf(com.auraplayer.util.EqAbState()) }
    val currentEqSnapshot: () -> com.auraplayer.util.EqualizerSnapshot = {
        com.auraplayer.util.EqualizerSnapshot(
            bands = (0 until 10).map { bandLevels[it] },
            bassBoost = bassBoost,
            virtualizer = virtualizer,
            loudness = loudness
        )
    }
    val applyEqSnapshot: (com.auraplayer.util.EqualizerSnapshot) -> Unit = { snap ->
        for (i in 0 until 10) {
            val level = snap.bands.getOrElse(i) { 0f }
            bandLevels[i] = level
            eqManager.setBandLevel(i, level)
        }
        bassBoost = snap.bassBoost
        virtualizer = snap.virtualizer
        loudness = snap.loudness
        eqManager.setBassBoostStrength((snap.bassBoost * 10).toInt().toShort())
        eqManager.setVirtualizerStrength((snap.virtualizer * 10).toInt().toShort())
        eqManager.setLoudnessGain((snap.loudness * 10).toInt())
    }
    var crossfadeSeconds by remember { mutableIntStateOf(playlistManager.getCrossfadeSeconds()) }
    var isKaraokeEnabled by remember { mutableStateOf(eqManager.isKaraokeMode) }
    var isSpatial8D by remember { mutableStateOf(eqManager.isSpatial8DEnabled) }
    var selectedEqTab by remember { mutableIntStateOf(0) }
    val headphoneManager = remember { HeadphoneManager(context) }
    val settingsManager = remember { SettingsManager.getInstance(context) }
    LaunchedEffect(Unit) {
        // Solo lectura del dispositivo: no re-aplica AutoEQ ni muestra avisos al abrir la pantalla.
        headphoneManager.refreshAudioDevices(applyAutoEq = false)
    }
    val applyPresetUi: (Int) -> Unit = { index ->
        selectedPreset = index
        selectedProfile = -1
        eqManager.setProfileIndex(-1)
        eqManager.applyPreset(index)
        for (i in 0 until 10) bandLevels[i] = eqManager.bandLevels[i]
        bassBoost = eqManager.bassStrength / 10f
        virtualizer = eqManager.virtualizerStrength / 10f
        loudness = eqManager.loudnessGain / 10f
    }

    val visManager = remember { RealtimeVisualizerManager.instance }
    LaunchedEffect(Unit) { visManager.init(context) }
    val audioSessionId by visManager.sessionIdState.collectAsState()
    var hasVisualizerPermission by remember {
        mutableStateOf(RealtimeVisualizerManager.hasCapturePermission(context))
    }
    val visualizerPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasVisualizerPermission = RealtimeVisualizerManager.hasCapturePermission(context)
        if (granted) {
            visManager.init(context)
            visManager.reattachCurrentSession()
        }
    }
    val reducedMotion = rememberReducedMotion()
    val inForeground = rememberIsAppInForeground()
    val visualizerActive = AudioEffectsGating.shouldRunVisualizer(
        isPlaying = isPlaying,
        isAppInForeground = inForeground,
        reducedMotion = reducedMotion,
        audioSessionId = audioSessionId
    )
    val usesOrganicFallback = AudioEffectsGating.useOrganicFallback(
        isPlaying = isPlaying,
        hasRecentRealData = visManager.hasRecentRealData(),
        hardwareAttached = visManager.isHardwareAttached()
    )
    var meterTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(visualizerActive) {
        if (!visualizerActive) {
            meterTick = 0L
            return@LaunchedEffect
        }
        while (true) {
            meterTick = SystemClock.uptimeMillis()
            delay(METER_TICK_MS)
        }
    }
    LaunchedEffect(visualizerActive) {
        visManager.setSuspended(!visualizerActive)
    }
    DisposableEffect(Unit) {
        onDispose {
            visManager.setSuspended(true)
        }
    }
    val fallbackMessage = AudioEffectsGating.fallbackMessage(
        audioSessionId = audioSessionId,
        hardwareAvailable = visManager.isHardwareAttached()
    )

    val themePrimary = MaterialTheme.colorScheme.primary
    val themeSecondary = MaterialTheme.colorScheme.secondary
    val themeBackground = DeathNoteColors.Void
    val atmosphericGradient = remember(themePrimary, themeSecondary) {
        Brush.verticalGradient(
            listOf(
                DeathNoteColors.BloodRed.copy(alpha = 0.10f),
                DeathNoteColors.ColdTeal.copy(alpha = 0.05f),
                DeathNoteColors.Void,
                DeathNoteColors.Void
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(themeBackground)
    ) {
        if (com.auraplayer.ui.theme.isMysteriousAccent(playlistManager.getThemeAccent())) {
            com.auraplayer.ui.components.MysteriousAtmosphereLayer(intensity = 0.8f)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(atmosphericGradient)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
        // Death Note HUD: AUDIO//DSP + visualizador real (FFT) con fallback orgánico
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "AUDIO//DSP",
                    fontFamily = DeathNoteTitleFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    color = DeathNoteColors.Bone
                )
                Text(
                    text = "SYS://DEATH-NOTE-EQ // 10 BANDAS",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = DeathNoteColors.ColdTeal
                )
            }
            DeathNoteChamferButton(
                onClick = {
                    com.auraplayer.audio.AuraHaptic.click(view)
                    eqManager.applyPreset(0)
                    eqManager.setProfileIndex(-1)
                    selectedPreset = 0
                    selectedProfile = -1
                    for (i in 0 until 10) bandLevels[i] = 0f
                    bassBoost = 0f
                    virtualizer = 0f
                    loudness = 0f
                    abState = com.auraplayer.util.EqAbState()
                    if (isSpatial8D) {
                        isSpatial8D = false
                        eqManager.setSpatial8DEnabled(false)
                    }
                },
                active = true,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "RESET",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = DeathNoteColors.Bone
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .deathNoteChamferPanel(
                    cut = 10.dp,
                    background = DeathNoteColors.Panel.copy(alpha = 0.94f),
                    borderColor = DeathNoteColors.PanelBorder,
                    hardShadow = 3.dp
                )
                .deathNoteCornerTicks(color = DeathNoteColors.Bone.copy(alpha = 0.35f), length = 6.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        visualizerActive && !usesOrganicFallback -> "LIVE // FFT 32"
                        visualizerActive -> "LIVE // ORGÁNICO"
                        reducedMotion -> "STANDBY // REDUCED MOTION"
                        !isPlaying -> "STANDBY // PAUSA"
                        !inForeground -> "STANDBY // SEGUNDO PLANO"
                        else -> "STANDBY // SIN SESIÓN"
                    },
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = if (visualizerActive) DeathNoteColors.ColdTeal else DeathNoteColors.Muted
                )
                Text(
                    text = "SESIÓN ${if (audioSessionId > 0)"#$audioSessionId" else "—"} // ${if (isEqEnabled)"EQ ON" else "EQ OFF"}",
                    fontFamily = DeathNoteHudFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = if (isEqEnabled) DeathNoteColors.Bone else DeathNoteColors.Muted
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            DeathNoteThinBarsVisualizer(
                active = visualizerActive,
                organic = usesOrganicFallback,
                modifier = Modifier.fillMaxWidth()
            )
            if (fallbackMessage != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "// $fallbackMessage",
                    fontFamily = DeathNoteBodyFamily,
                    fontSize = 12.sp,
                    color = DeathNoteColors.Muted
                )
            }
            if (!hasVisualizerPermission) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "// FFT real requiere permiso de micrófono (no graba audio).",
                        fontFamily = DeathNoteBodyFamily,
                        fontSize = 12.sp,
                        color = DeathNoteColors.Muted,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    DeathNoteChamferButton(
                        onClick = {
                            visualizerPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        },
                        active = true,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "ACTIVAR FFT",
                            fontFamily = DeathNoteHudFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = DeathNoteColors.Bone
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        // Master Toggle Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    6.dp,
                    RoundedCornerShape(20.dp),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        )
                    ),
                    shape = RoundedCornerShape(20.dp)
                ),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Aura Studio Effects",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (isEqEnabled) "DSP 32-bit Float • 10 Bandas" else "Desactivado",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isEqEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isEqEnabled,
                    onCheckedChange = {
                        isEqEnabled = it
                        eqManager.setEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Dual-Tab Console Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
                .border(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .padding(4.dp)
        ) {
            val tabs = listOf("Ecualizador y Presets","Efectos e Inmersión")
            tabs.forEachIndexed { index, title ->
                val isSelected = selectedEqTab == index
                val tabModifier = if (isSelected) {
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                                )
                            )
                        )
                } else {
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                }
                Box(
                    modifier = tabModifier
                        .clickable {
                            com.auraplayer.audio.AuraHaptic.click(view)
                            selectedEqTab = index
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Color(0xFFC5D2E0),
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (selectedEqTab == 0) {
            // TAB 0: Ecualizador, Perfiles Acústicos, Presets & Temas

            // Headphone & Output Acoustic Device Profiles
            Text(
                text = "PERFILES ACÚSTICOS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(deviceProfiles) { index, profile ->
                    FilterChip(
                        selected = selectedProfile == index,
                        onClick = {
                            selectedProfile = index
                            eqManager.setProfileIndex(index)
                            selectedPreset = -1
                            when (index) {
                                0 -> { // In-Ear
                                    eqManager.applyPreset(3) // Neon Pop
                                    virtualizer = 60f
                                    bassBoost = 45f
                                }
                                1 -> { // Over-Ear Bass
                                    eqManager.applyPreset(1) // Cyber Bass
                                    bassBoost = 85f
                                    virtualizer = 50f
                                }
                                2 -> { // Car Audio
                                    eqManager.applyPreset(4) // Rock
                                    loudness = 40f
                                    virtualizer = 30f
                                }
                                3 -> { // Studio Flat
                                    eqManager.applyPreset(0) // Flat
                                    bassBoost = 0f
                                    virtualizer = 0f
                                    loudness = 0f
                                }
                                4 -> { // Phone Speaker
                                    eqManager.applyPreset(2) // Vocal
                                    loudness = 80f
                                    bassBoost = 20f
                                }
                            }
                            for (i in 0 until 10) bandLevels[i] = eqManager.bandLevels[i]
                            eqManager.setBassBoostStrength((bassBoost * 10).toInt().toShort())
                            eqManager.setVirtualizerStrength((virtualizer * 10).toInt().toShort())
                            eqManager.setLoudnessGain((loudness * 10).toInt())
                        },
                        label = { Text(profile, fontSize = 12.sp) },
                        enabled = isEqEnabled,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // HUD futurista: salida de audio activa + AutoEQ por dispositivo
            val activeDevice = headphoneManager.currentDevice
            val recommendedIdx = activeDevice?.recommendedPresetIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        10.dp,
                        FuturisticCutShape,
                        spotColor = FuturisticHudColors.Cyan.copy(alpha = 0.35f)
                    )
                    .clip(FuturisticCutShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0C1838), Color(0xFF060B18), FuturisticHudColors.Void)
                        )
                    )
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                FuturisticHudColors.Cyan.copy(alpha = 0.75f),
                                FuturisticHudColors.Violet.copy(alpha = 0.65f),
                                FuturisticHudColors.Cyan.copy(alpha = 0.25f)
                            )
                        ),
                        FuturisticCutShape
                    )
                    .hudCornerBrackets(color = FuturisticHudColors.Cyan, length = 12.dp)
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(FuturisticCutShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            FuturisticHudColors.Cyan.copy(alpha = 0.9f),
                                            FuturisticHudColors.Violet.copy(alpha = 0.9f)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    activeDevice?.isBluetooth == true -> Icons.Default.Bluetooth
                                    activeDevice?.isSpeaker == true -> Icons.Default.Speaker
                                    else -> Icons.Default.Headphones
                                },
                                contentDescription = null,
                                tint = FuturisticHudColors.Void,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SALIDA DE AUDIO // AUTO-EQ",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.3.sp,
                                color = FuturisticHudColors.Cyan
                            )
                            Text(
                                text = activeDevice?.name ?: "Sin dispositivo detectado",
                                color = FuturisticHudColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(activeDevice?.typeName ?: "Audio")
                                    activeDevice?.sampleRatesText?.let { append(" · $it") }
                                    activeDevice?.channelText?.let { append(" · $it") }
                                },
                                color = FuturisticHudColors.TextMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        activeDevice?.batteryPercent?.let { batt ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = FuturisticHudColors.Lime,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "$batt%",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FuturisticHudColors.Lime
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PRESET RECOMENDADO",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 12.sp,
                                letterSpacing = 1.1.sp,
                                color = FuturisticHudColors.TextMuted
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    tint = if (recommendedIdx != null) FuturisticHudColors.Cyan else FuturisticHudColors.TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = activeDevice?.recommendedPresetName ?: "Sin coincidencia",
                                    color = if (recommendedIdx != null) FuturisticHudColors.Cyan else FuturisticHudColors.TextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (recommendedIdx != null) {
                            Box(
                                modifier = Modifier
                                    .clip(FuturisticCutShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                FuturisticHudColors.Cyan.copy(alpha = 0.22f),
                                                FuturisticHudColors.Violet.copy(alpha = 0.22f)
                                            )
                                        )
                                    )
                                    .border(1.dp, FuturisticHudColors.Cyan.copy(alpha = 0.7f), FuturisticCutShape)
                                    .clickable(enabled = isEqEnabled) {
                                        com.auraplayer.audio.AuraHaptic.click(view)
                                        applyPresetUi(recommendedIdx)
                                        Toast.makeText(
                                            context,
                                            "AutoEQ aplicado: ${activeDevice?.recommendedPresetName ?: "Preset"}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "APLICAR",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = FuturisticHudColors.Cyan
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(FuturisticCutShape)
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, FuturisticHudColors.Violet.copy(alpha = 0.45f), FuturisticCutShape)
                                .clickable {
                                    com.auraplayer.audio.AuraHaptic.click(view)
                                    val currentPreset = if (selectedPreset >= 0) selectedPreset else eqManager.currentPresetIndex
                                    val targetDevice = activeDevice
                                    if (targetDevice == null || currentPreset < 0) {
                                        Toast.makeText(
                                            context,
                                            "Elige un preset del ecualizador para vincularlo",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        headphoneManager.setCustomDevicePreset(targetDevice.name, currentPreset)
                                        val presetName = presets.getOrElse(currentPreset) { "Personalizado" }
                                        Toast.makeText(
                                            context,
                                            "Preset \"$presetName\" vinculado a ${targetDevice.name}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null,
                                    tint = FuturisticHudColors.Violet,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "VINCULAR PRESET ACTUAL",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = FuturisticHudColors.TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "AUTO",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = FuturisticHudColors.TextMuted
                            )
                            Switch(
                                checked = settingsManager.autoEqBluetooth,
                                onCheckedChange = {
                                    com.auraplayer.audio.AuraHaptic.click(view)
                                    settingsManager.setAutoEqBluetoothEnabled(it)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FuturisticHudColors.Void,
                                    checkedTrackColor = FuturisticHudColors.Cyan,
                                    uncheckedThumbColor = FuturisticHudColors.TextMuted,
                                    uncheckedTrackColor = FuturisticHudColors.Panel
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Presets Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PRESETS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.5.sp
                )
                if (selectedPreset == -1 || bandLevels.any { it != 0f }) {
                    Text(
                        text = "Restablecer Flat",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clickable {
                                com.auraplayer.audio.AuraHaptic.click(view)
                                eqManager.applyPreset(0)
                                selectedPreset = 0
                                selectedProfile = -1
                                eqManager.setProfileIndex(-1)
                                for (i in 0 until 10) bandLevels[i] = 0f
                                bassBoost = 0f
                                virtualizer = 0f
                                loudness = 0f
                                abState = com.auraplayer.util.EqAbState()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selectedPreset == -1) {
                    item {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text("Personalizado") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                itemsIndexed(presets) { index, preset ->
                    FilterChip(
                        selected = selectedPreset == index,
                        onClick = {
                            selectedPreset = index
                            selectedProfile = -1
                            eqManager.setProfileIndex(-1)
                            eqManager.applyPreset(index)
                            for (i in 0 until 10) {
                                bandLevels[i] = eqManager.bandLevels[i]
                            }
                            bassBoost = eqManager.bassStrength / 10f
                            virtualizer = eqManager.virtualizerStrength / 10f
                            loudness = eqManager.loudnessGain / 10f
                        },
                        label = { Text(preset) },
                        enabled = isEqEnabled,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 10-Band Graphic Equalizer
            Text(
                text = "Ecualizador de 10 Bandas",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Toca o arrastra los nodos · medidores en vivo",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        com.auraplayer.util.EqAbState.SLOT_A,
                        com.auraplayer.util.EqAbState.SLOT_B
                    ).forEach { slot ->
                        val activeSlot = abState.activeSlot == slot
                        val hasSnapshot = abState.snapshotFor(slot) != null
                        Box(
                            modifier = Modifier
                                .size(width = 58.dp, height = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (activeSlot) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                )
                                .border(
                                    1.dp,
                                    if (activeSlot) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = isEqEnabled && !activeSlot) {
                                    com.auraplayer.audio.AuraHaptic.click(view)
                                    val (nextState, snapshot) =
                                        com.auraplayer.util.EqualizerAbLogic.select(
                                            state = abState,
                                            targetSlot = slot,
                                            current = currentEqSnapshot()
                                        )
                                    abState = nextState
                                    if (snapshot != null) applyEqSnapshot(snapshot)
                                    selectedPreset = -1
                                    selectedProfile = -1
                                }
                                .semantics {
                                    contentDescription = "Comparación A/B, ranura $slot"
                                    stateDescription = when {
                                        activeSlot -> "Activa"
                                        hasSnapshot -> "Guardada, toca para escuchar"
                                        else -> "Vacía, copia la configuración actual"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "EQ $slot",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = if (activeSlot) Color.White else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Studio Parametric Frequency Response Spline (interactiva + medidores en vivo)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .shadow(6.dp, RoundedCornerShape(20.dp), spotColor = Color.Black.copy(alpha = 0.5f))
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0C101A))
                    .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .pointerInput(isEqEnabled) {
                            if (!isEqEnabled) return@pointerInput
                            val padH = 16.dp.toPx()
                            fun applyPoint(position: Offset) {
                                val width = size.width.toFloat()
                                val height = size.height.toFloat()
                                val stepX = (width - 2 * padH) / 9f
                                if (stepX <= 0f || height <= 0f) return
                                val index = ((position.x - padH) / stepX).roundToInt().coerceIn(0, 9)
                                val centerY = height / 2f
                                val curveHeight = height * 0.40f
                                val raw = ((centerY - position.y) / curveHeight) * 12f
                                val level = ((raw * 2f).roundToInt() / 2f).coerceIn(-12f, 12f)
                                if (bandLevels[index] != level) {
                                    bandLevels[index] = level
                                    eqManager.setBandLevel(index, level)
                                    selectedPreset = -1
                                    selectedProfile = -1
                                }
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                com.auraplayer.audio.AuraHaptic.tick(view)
                                applyPoint(down.position)
                                down.consume()
                                drag(down.id) { change ->
                                    applyPoint(change.position)
                                    change.consume()
                                }
                            }
                        }
                        .semantics {
                            contentDescription = "Curva del ecualizador interactiva. Toca o arrastra los nodos para ajustar cada banda."
                            stateDescription = if (isEqEnabled) {
                                bandFrequencies.mapIndexed { i, f ->
                                    "$f ${if (bandLevels[i] > 0) "+" else ""}${bandLevels[i].toInt()} decibelios"
                                }.joinToString(", ")
                            } else {
                                "Ecualizador desactivado"
                            }
                        }
                ) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val padH = 16f
                        val centerY = h / 2f
                        val curveHeight = h * 0.40f
                        val meterStepX = (w - 2 * padH) / 9f

                        // Medidores en vivo por banda (detrás de la curva, gated por MotionGate/foreground)
                        val nowSec = meterTick / 1000.0
                        for (i in 0 until 10) {
                            val energy = if (!visualizerActive) {
                                0f
                            } else {
                                val rawEnergy = if (usesOrganicFallback) {
                                    val base = (sin(nowSec * 4.4 + i * 0.55) + 1.0) * 0.5
                                    val kick = if (sin(nowSec * 3.1) > 0.55) 0.2 else 0.0
                                    ((base * 0.62 + kick).coerceIn(0.08, 1.0)).toFloat()
                                } else {
                                    visManager.getBand(i, 10, true)
                                }
                                AudioEffectsGating.barEnergy(
                                    liveEnergy = rawEnergy,
                                    barIndex = i,
                                    totalBars = 10,
                                    active = true
                                )
                            }
                            val colWidth = (meterStepX * 0.42f).coerceAtLeast(4f)
                            val colX = padH + i * meterStepX - colWidth / 2f
                            val colHeight = h * 0.86f * energy
                            if (energy > 0f && colHeight > 1f) {
                                drawRect(
                                    color = if (isEqEnabled) {
                                        themePrimary.copy(alpha = 0.18f)
                                    } else {
                                        Color(0xFFA9BEE3).copy(alpha = 0.10f)
                                    },
                                    topLeft = Offset(colX, h - colHeight - 2f),
                                    size = Size(colWidth, colHeight)
                                )
                                drawLine(
                                    color = themePrimary.copy(alpha = 0.5f),
                                    start = Offset(colX, h - colHeight - 2f),
                                    end = Offset(colX + colWidth, h - colHeight - 2f),
                                    strokeWidth = 1.5f
                                )
                            }
                        }

                        // Grid baseline 0dB
                        drawLine(
                            color = Color.White.copy(alpha = 0.15f),
                            start = Offset(padH, centerY),
                            end = Offset(w - padH, centerY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                        // Grid lines for +12dB and -12dB
                        drawLine(
                            color = Color.White.copy(alpha = 0.06f),
                            start = Offset(padH, centerY - curveHeight),
                            end = Offset(w - padH, centerY - curveHeight),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.06f),
                            start = Offset(padH, centerY + curveHeight),
                            end = Offset(w - padH, centerY + curveHeight),
                            strokeWidth = 1f
                        )

                        // Compute points
                        val points = mutableListOf<Offset>()
                        val stepX = (w - 2 * padH) / 9f
                        for (i in 0 until 10) {
                            val level = if (isEqEnabled && i < bandLevels.size) bandLevels[i] else 0f
                            val px = padH + i * stepX
                            val py = centerY - (level / 12f) * curveHeight
                            points.add(Offset(px, py))
                        }

                        // Build smooth cubic curve
                        val strokePath = Path()
                        val fillPath = Path()

                        if (points.isNotEmpty()) {
                            strokePath.moveTo(points[0].x, points[0].y)
                            fillPath.moveTo(points[0].x, centerY)
                            fillPath.lineTo(points[0].x, points[0].y)

                            for (i in 0 until points.size - 1) {
                                val p0 = points[i]
                                val p1 = points[i + 1]
                                val cpX1 = p0.x + (p1.x - p0.x) / 2f
                                val cpY1 = p0.y
                                val cpX2 = p0.x + (p1.x - p0.x) / 2f
                                val cpY2 = p1.y
                                strokePath.cubicTo(cpX1, cpY1, cpX2, cpY2, p1.x, p1.y)
                                fillPath.cubicTo(cpX1, cpY1, cpX2, cpY2, p1.x, p1.y)
                            }

                            fillPath.lineTo(points.last().x, centerY)
                            fillPath.close()

                            // Draw Fill Gradient
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        themePrimary.copy(alpha = if (isEqEnabled) 0.35f else 0.08f),
                                        Color.Transparent
                                    )
                                )
                            )

                            // Draw Smooth Spline Line
                            drawPath(
                                path = strokePath,
                                color = if (isEqEnabled) themePrimary else Color(0xFFA9BEE3),
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            )

                            // Draw Nodes
                            for (p in points) {
                                drawCircle(
                                    color = if (isEqEnabled) themePrimary else Color(0xFFA9BEE3),
                                    radius = 3.5.dp.toPx(),
                                    center = p
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 1.5.dp.toPx(),
                                    center = p
                                )
                            }
                        }
                    }

                    // dB Legends
                    Text(
                        text = "+12 dB",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                    Text(
                        text = "0 dB",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    Text(
                        text = "-12 dB",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.align(Alignment.BottomStart)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        6.dp,
                        RoundedCornerShape(20.dp),
                        spotColor = themePrimary.copy(alpha = 0.25f)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(themePrimary.copy(alpha = 0.30f), themeSecondary.copy(alpha = 0.14f))
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    bandFrequencies.forEachIndexed { index, freq ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = freq,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(62.dp)
                            )
                            Slider(
                                value = bandLevels[index],
                                onValueChange = { newVal ->
                                    bandLevels[index] = newVal
                                    eqManager.setBandLevel(index, newVal)
                                    selectedPreset = -1
                                    selectedProfile = -1
                                },
                                valueRange = -12f..12f,
                                enabled = isEqEnabled,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics {
                                        contentDescription = "Ecualizador, banda de $freq"
                                        stateDescription = "${if (bandLevels[index] > 0)"+" else ""}${bandLevels[index].toInt()} decibelios"
                                    }
                            )
                            Text(
                                text = "${if (bandLevels[index] > 0)"+" else ""}${bandLevels[index].toInt()} dB",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.width(48.dp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Cyber Theme Accent Picker
            Text(
                text = "TEMAS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1E2842), Color(0xFF101626))
                        )
                    ),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Color de Acento", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    val accents = listOf(
                        Triple("MYSTIC_OBSIDIAN","Misterio", Color(0xFFB388FF)),
                        Triple("MIDNIGHT_ECLIPSE","Eclipse", Color(0xFFFF2A55)),
                        Triple("PHANTOM_SPECTER","Espectro", Color(0xFF00FF9D)),
                        Triple("NEBULA_ENIGMA","Nebulosa", Color(0xFFE040FB)),
                        Triple("AMOLED","AMOLED", Color(0xFF38BDF8)),
                        Triple("CYBERPUNK","Cyberpunk", Color(0xFF00F0FF)),
                        Triple("SUNSET_GOLD","Sunset", Color(0xFFFFD700)),
                        Triple("PURPLE","Velvet", Color(0xFFA855F7)),
                        Triple("CYAN","Matrix", Color(0xFF06B6D4)),
                        Triple("MAGENTA","Magenta", Color(0xFFF43F5E)),
                        Triple("GREEN","Emerald", Color(0xFF10B981))
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(accents) { _, (key, label, color) ->
                            val isSelected = currentAccent.equals(key, ignoreCase = true)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        com.auraplayer.audio.AuraHaptic.click(view)
                                        playlistManager.setThemeAccent(key)
                                        onAccentChange(key)
                                        android.widget.Toast.makeText(context, "Tema activado: $label", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) Color.White else Color.Transparent,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (key == "AMOLED") {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // TAB 1: Efectos de Estudio & Inmersión

            // Sound Enhancement Rack (Bass Boost, 3D Virtualizer, Loudness)
            Text(
                text = "MEJORA ACÚSTICA",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1E2842), Color(0xFF101626))
                        )
                    ),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Bass Boost
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (com.auraplayer.ui.theme.isMysteriousAccent(currentAccent)) "Latido del Abismo ᛟ" else "Graves (Bass)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = "${bassBoost.toInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        }
                        Slider(
                            value = bassBoost,
                            onValueChange = {
                                bassBoost = it
                                eqManager.setBassBoostStrength((it * 10).toInt().toShort())
                            },
                            valueRange = 0f..100f,
                            enabled = isEqEnabled,
                            modifier = Modifier.semantics {
                                contentDescription = "Intensidad de graves"
                                stateDescription = "${bassBoost.toInt()} por ciento"
                            },
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.secondary, activeTrackColor = MaterialTheme.colorScheme.secondary)
                        )
                    }

                    // 3D Virtualizer
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.SurroundSound, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = "Virtualizador 3D", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Text(text = "${virtualizer.toInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        }
                        Slider(
                            value = virtualizer,
                            onValueChange = {
                                virtualizer = it
                                eqManager.setVirtualizerStrength((it * 10).toInt().toShort())
                            },
                            valueRange = 0f..100f,
                            enabled = isEqEnabled,
                            modifier = Modifier.semantics {
                                contentDescription = "Virtualizador"
                                stateDescription = "${virtualizer.toInt()} por ciento"
                            },
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.tertiary, activeTrackColor = MaterialTheme.colorScheme.tertiary)
                        )
                    }

                    // Loudness Boost
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = "Sonoridad (Loudness)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Text(text = "${loudness.toInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                        }
                        Slider(
                            value = loudness,
                            onValueChange = {
                                loudness = it
                                eqManager.setLoudnessGain((it * 10).toInt())
                            },
                            valueRange = 0f..100f,
                            enabled = isEqEnabled,
                            modifier = Modifier.semantics {
                                contentDescription = "Sonoridad"
                                stateDescription = "${loudness.toInt()} por ciento"
                            },
                            colors = SliderDefaults.colors(thumbColor = Color(0xFFF59E0B), activeTrackColor = Color(0xFFF59E0B))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Spatial 8D Audio Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        5.dp,
                        RoundedCornerShape(18.dp),
                        spotColor = if (isSpatial8D) Color(0xFF38BDF8).copy(alpha = 0.35f) else Color.Black
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            if (isSpatial8D) listOf(Color(0xFF16273C), Color(0xFF0C1622))
                            else listOf(Color(0xFF1A2234), Color(0xFF0F1420))
                        )
                    ),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .shadow(3.dp, CircleShape)
                                .clip(CircleShape)
                                .background(if (isSpatial8D) Color(0xFF38BDF8) else Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SurroundSound,
                                contentDescription = null,
                                tint = if (isSpatial8D) Color.Black else Color(0xFFC5D2E0),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Audio Espacial 8D",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSpatial8D) Color(0xFF38BDF8) else Color.White
                            )
                            Text(
                                text = if (isSpatial8D) "Envolvente 360°" else "Inmersión para audífonos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isSpatial8D,
                        onCheckedChange = {
                            isSpatial8D = it
                            eqManager.setSpatial8DEnabled(it)
                            virtualizer = eqManager.virtualizerStrength / 10f
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF38BDF8)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Karaoke Mode Card (Vocal Attenuation)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        5.dp,
                        RoundedCornerShape(18.dp),
                        spotColor = if (isKaraokeEnabled) Color(0xFFF43F5E).copy(alpha = 0.35f) else Color.Black
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            if (isKaraokeEnabled) listOf(Color(0xFF2A1522), Color(0xFF180D16))
                            else listOf(Color(0xFF1A2234), Color(0xFF0F1420))
                        )
                    ),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .shadow(3.dp, CircleShape)
                                .clip(CircleShape)
                                .background(if (isKaraokeEnabled) Color(0xFFF43F5E) else Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = if (isKaraokeEnabled) Color.White else Color(0xFFC5D2E0),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Modo Karaoke",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isKaraokeEnabled) Color(0xFFF43F5E) else Color.White
                            )
                            Text(
                                text = if (isKaraokeEnabled) "Voz atenuada" else "Atenúa la voz principal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isKaraokeEnabled,
                        onCheckedChange = {
                            isKaraokeEnabled = it
                            eqManager.setKaraokeMode(it)
                            for (i in 0 until 10) bandLevels[i] = eqManager.bandLevels[i]
                            virtualizer = eqManager.virtualizerStrength / 10f
                            bassBoost = eqManager.bassStrength / 10f
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFFF43F5E)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // DJ Crossfade Engine
            Text(
                text = "CROSSFADE & GAPLESS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1E2842), Color(0xFF101626))
                        )
                    ),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "Fundido Cruzado", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (crossfadeSeconds == 0) "Desactivado" else "${crossfadeSeconds}s entre pistas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (crossfadeSeconds == 0) "OFF" else "${crossfadeSeconds}s",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Slider(
                        value = crossfadeSeconds.toFloat(),
                        onValueChange = {
                            val sec = com.auraplayer.audio.PlaybackPolishLogic.normalizeCrossfadeSeconds(it.toInt())
                            crossfadeSeconds = sec
                            playlistManager.setCrossfadeSeconds(sec)
                        },
                        valueRange = 0f..3f,
                        steps = 2,
                        modifier = Modifier.semantics {
                            contentDescription = "Duración del fundido cruzado"
                            stateDescription = if (crossfadeSeconds == 0) "Desactivado" else "${crossfadeSeconds} segundos"
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // ReplayGain Normalization
                    var isReplayGain by remember { mutableStateOf(playlistManager.isReplayGainEnabled()) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "ReplayGain", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Volumen uniforme sin saturación",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isReplayGain,
                            onCheckedChange = {
                                isReplayGain = it
                                playlistManager.setReplayGainEnabled(it)
                                com.auraplayer.audio.EqualizerManager.instance.setReplayGainEnabled(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Autoplay / Radio Mode
                    var isAutoplay by remember { mutableStateOf(playlistManager.isAutoplayEnabled()) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Autoplay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Continúa temas similares al terminar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isAutoplay,
                            onCheckedChange = {
                                isAutoplay = it
                                playlistManager.setAutoplayEnabled(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

@Composable
private fun DeathNoteThinBarsVisualizer(
    active: Boolean,
    organic: Boolean,
    modifier: Modifier = Modifier
) {
    val visManager = remember { RealtimeVisualizerManager.instance }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        if (!active) {
            tick = 0L
            return@LaunchedEffect
        }
        while (true) {
            tick = SystemClock.uptimeMillis()
            delay(60L)
        }
    }
    Canvas(
        modifier = modifier
            .height(52.dp)
            .semantics { contentDescription = "Visualizador HUD Death Note" }
    ) {
        val totalBars = 28
        val gap = size.width * 0.012f
        val barWidth = ((size.width - gap * (totalBars - 1)) / totalBars).coerceAtLeast(1f)
        val timeSec = tick / 1000.0
        for (i in 0 until totalBars) {
            val rawEnergy: Float = if (!active) {
                0f
            } else if (organic) {
                val base = (sin(timeSec * 4.4 + i * 0.45) + 1.0) * 0.5
                val kick = if (sin(timeSec * 3.1) > 0.55) 0.26 else 0.0
                val harmonic = (sin(timeSec * 8.2 + i * 0.8) + 1.0) * 0.12
                (base * 0.55 + kick + harmonic).coerceIn(0.06, 1.0).toFloat()
            } else {
                visManager.getBand(i, totalBars, true)
            }
            val energy = AudioEffectsGating.barEnergy(
                liveEnergy = rawEnergy,
                barIndex = i,
                totalBars = totalBars,
                active = active
            )
            val barHeight = (size.height * energy).coerceAtLeast(2f)
            val color = when {
                i < totalBars / 3 -> DeathNoteColors.BloodRed
                i < (totalBars * 2) / 3 -> DeathNoteColors.Bone
                else -> DeathNoteColors.ColdTeal
            }
            drawRect(
                color = if (active) color.copy(alpha = 0.92f) else color.copy(alpha = 0.22f),
                topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight)
            )
        }
    }
}
