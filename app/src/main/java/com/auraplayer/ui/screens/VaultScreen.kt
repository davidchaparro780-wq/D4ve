package com.auraplayer.ui.screens

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.auraplayer.util.findActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.MediaRepository
import com.auraplayer.data.repository.VaultItem
import com.auraplayer.data.repository.VaultManager
import com.auraplayer.util.AppLog
import com.auraplayer.util.BiometricHelper
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.runtime.saveable.rememberSaveable

private const val TAG = "VaultScreen"

data class PendingVaultDelete(
    val vaultFile: File,
    val sourcePath: String?
) : java.io.Serializable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    vaultManager: VaultManager,
    onBack: () -> Unit,
    onPlayHiddenVideo: (MediaModel) -> Unit,
    mediaRepository: MediaRepository? = null,
    availableVideos: List<MediaModel> = emptyList(),
    onVideosChanged: ((List<MediaModel>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()

    var showInAppPicker by remember { mutableStateOf(false) }

    // Smooth Back Navigation: closes picker if open, or returns to previous screen locking vault
    BackHandler {
        if (showInAppPicker) {
            showInAppPicker = false
        } else {
            vaultManager.lock()
            onBack()
        }
    }

    var isUnlocked by remember { mutableStateOf(false) }
    var isPinSet by remember { mutableStateOf(vaultManager.isPinSet()) }
    val isBiometricAvailable = remember { BiometricHelper.isBiometricAvailable(context) }
    var biometricLaunchedOnce by remember { mutableStateOf(false) }

    // PIN Setup / Entry state
    var enteredPin by remember { mutableStateOf("") }
    var setupFirstPin by remember { mutableStateOf("") }
    var setupStep by remember { mutableIntStateOf(0) } // 0: Enter Pin or Setup Step 1, 1: Confirm Setup Pin
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun triggerBiometrics() {
        if (activity != null && isPinSet && vaultManager.isBiometricEnabled() && isBiometricAvailable) {
            BiometricHelper.authenticate(
                activity = activity,
                title = "Bóveda Privada DaVE",
                subtitle = "Toca el sensor de huella digital para desbloquear",
                onSuccess = {
                    vaultManager.unlockWithBiometrics()
                    isUnlocked = true
                    errorMessage = null
                },
                onError = { err ->
                    errorMessage = err
                }
            )
        }
    }

    LaunchedEffect(isPinSet) {
        if (isPinSet && vaultManager.isBiometricEnabled() && isBiometricAvailable && !biometricLaunchedOnce) {
            biometricLaunchedOnce = true
            triggerBiometrics()
        }
    }

    val vaultPrefs = remember { context.getSharedPreferences("dave_vault_prefs", Context.MODE_PRIVATE) }
    var isBannerDismissed by remember { mutableStateOf(vaultPrefs.getBoolean("vault_banner_dismissed", false)) }
    var isCalculatorCamouflage by remember { mutableStateOf(vaultPrefs.getBoolean("vault_calculator_camouflage", false)) }

    // Calculator Camouflage State
    var calcDisplay by remember { mutableStateOf("0") }
    var calcExpression by remember { mutableStateOf("") }
    var calcPendingOp by remember { mutableStateOf<String?>(null) }
    var calcShouldClearOnNextDigit by remember { mutableStateOf(false) }

    // Restore media with PIN confirmation state
    var itemToRestoreWithPin by remember { mutableStateOf<VaultItem?>(null) }
    var restorePinEntered by remember { mutableStateOf("") }
    var restorePinError by remember { mutableStateOf<String?>(null) }

    // Vault contents state
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Videos, 1: Photos
    var vaultItems by remember { mutableStateOf<List<VaultItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    var selectedItemForMenu by remember { mutableStateOf<VaultItem?>(null) }
    var previewPhotoItem by remember { mutableStateOf<VaultItem?>(null) }

    fun refreshItems() {
        scope.launch {
            isLoading = true
            vaultItems = vaultManager.getVaultItems()
            isLoading = false
        }
    }

    LaunchedEffect(isUnlocked) {
        if (isUnlocked) {
            refreshItems()
        }
    }

    var inAppPickerIsVideo by remember { mutableStateOf(true) }
    var deviceMediaList by remember { mutableStateOf<List<MediaModel>>(emptyList()) }
    var selectedMediaIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pickerSearchQuery by remember { mutableStateOf("") }
    var isDeviceMediaLoading by remember { mutableStateOf(false) }

    var pendingVaultItemsToDelete by rememberSaveable { mutableStateOf<List<PendingVaultDelete>>(emptyList()) }
    val vaultDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pendingList = pendingVaultItemsToDelete
        pendingVaultItemsToDelete = emptyList()
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val count = pendingList.size
            pendingList.forEach { pending ->
                val realPath = pending.sourcePath
                if (realPath != null) {
                    try {
                        android.media.MediaScannerConnection.scanFile(context, arrayOf(realPath), null, null)
                    } catch (e: Exception) {
                        AppLog.w(TAG, "No se pudo refrescar el índice multimedia del sistema", e)
                    }
                }
            }
            val msg = if (count == 1) "Archivo ocultado de la galería y protegido en Bóveda" else "$count archivos ocultados de la galería y protegidos en Bóveda"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            refreshItems()
            scope.launch {
                val updated = mediaRepository?.loadVideoFiles() ?: emptyList()
                onVideosChanged?.invoke(updated)
            }
        } else {
            scope.launch {
                pendingList.forEach { pending ->
                    vaultManager.cleanVaultFile(pending.vaultFile)
                }
                refreshItems()
            }
            Toast.makeText(context, "Cancelado: los archivos permanecen en tu galería", Toast.LENGTH_SHORT).show()
        }
    }

    fun hideMediaItems(itemsToHide: List<MediaModel>, isVideo: Boolean) {
        if (itemsToHide.isEmpty()) return
        scope.launch {
            isLoading = true
            var successCount = 0
            val pendingDeleteList = mutableListOf<PendingVaultDelete>()
            val pendingDeleteUris = mutableListOf<Pair<Uri?, String?>>()

            for (media in itemsToHide) {
                vaultManager.markPathAsHidden(media.path)
                val copiedVaultFile = vaultManager.copyMediaToVault(
                    sourcePath = media.path,
                    sourceUri = media.uri,
                    isVideo = isVideo
                )
                if (copiedVaultFile != null) {
                    val deleted = vaultManager.deleteOriginalMedia(
                        context,
                        filePath = media.path,
                        uri = media.uri,
                        isVideo = isVideo
                    )
                    if (deleted) {
                        successCount++
                        try {
                            android.media.MediaScannerConnection.scanFile(context, arrayOf(media.path), null, null)
                        } catch (e: Exception) {
                            AppLog.w(TAG, "No se pudo refrescar el índice multimedia del sistema", e)
                        }
                    } else {
                        pendingDeleteList.add(PendingVaultDelete(copiedVaultFile, media.path))
                        pendingDeleteUris.add(Pair(media.uri, media.path))
                    }
                } else {
                    vaultManager.unmarkPathAsHidden(media.path)
                }
            }

            isLoading = false
            if (pendingDeleteList.isNotEmpty()) {
                val pendingIntent = vaultManager.getMultipleDeleteRequestPendingIntent(
                    context,
                    pendingDeleteUris,
                    isVideo = isVideo
                )
                if (pendingIntent != null) {
                    pendingVaultItemsToDelete = pendingDeleteList
                    vaultDeleteLauncher.launch(
                        androidx.activity.result.IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    )
                } else {
                    if (!vaultManager.hasAllFilesAccess()) {
                        Toast.makeText(context, "Para borrar de tu galería, activa el permiso de archivos", Toast.LENGTH_LONG).show()
                        vaultManager.openAllFilesAccessSettings(context)
                    } else {
                        val total = successCount + pendingDeleteList.size
                        val msg = if (total == 1) "Archivo protegido en la Bóveda" else "$total archivos protegidos en la Bóveda"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    refreshItems()
                    val updated = mediaRepository?.loadVideoFiles() ?: emptyList()
                    onVideosChanged?.invoke(updated)
                }
            } else if (successCount > 0) {
                val msg = if (successCount == 1) "Archivo ocultado de la galería y protegido en Bóveda" else "$successCount archivos ocultados de la galería y protegidos en Bóveda"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                refreshItems()
                val updated = mediaRepository?.loadVideoFiles() ?: emptyList()
                onVideosChanged?.invoke(updated)
            }
        }
    }

    fun hideFromPickerUris(uris: List<Uri>, isVideo: Boolean) {
        if (uris.isEmpty()) return
        scope.launch {
            isLoading = true
            var successCount = 0
            val pendingDeleteList = mutableListOf<PendingVaultDelete>()
            val pendingDeleteUris = mutableListOf<Pair<Uri?, String?>>()

            for (uri in uris) {
                val realPath = vaultManager.resolveRealPathFromUri(uri)
                if (realPath != null) {
                    vaultManager.markPathAsHidden(realPath)
                }
                val copiedVaultFile = vaultManager.copyMediaToVault(sourcePath = realPath, sourceUri = uri, isVideo = isVideo)
                if (copiedVaultFile != null) {
                    val deleted = vaultManager.deleteOriginalMedia(context, filePath = realPath, uri = uri, isVideo = isVideo)
                    if (deleted) {
                        successCount++
                        if (realPath != null) {
                            try {
                                android.media.MediaScannerConnection.scanFile(context, arrayOf(realPath), null, null)
                            } catch (e: Exception) {
                                AppLog.w(TAG, "No se pudo refrescar el índice multimedia del sistema", e)
                            }
                        }
                    } else {
                        pendingDeleteList.add(PendingVaultDelete(copiedVaultFile, realPath))
                        pendingDeleteUris.add(Pair(uri, realPath))
                    }
                } else {
                    if (realPath != null) vaultManager.unmarkPathAsHidden(realPath)
                }
            }

            isLoading = false
            if (pendingDeleteList.isNotEmpty()) {
                val pendingIntent = vaultManager.getMultipleDeleteRequestPendingIntent(context, pendingDeleteUris, isVideo = isVideo)
                if (pendingIntent != null) {
                    pendingVaultItemsToDelete = pendingDeleteList
                    vaultDeleteLauncher.launch(
                        androidx.activity.result.IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    )
                } else {
                    if (!vaultManager.hasAllFilesAccess()) {
                        Toast.makeText(context, "Para borrar de tu galería, activa el permiso de archivos", Toast.LENGTH_LONG).show()
                        vaultManager.openAllFilesAccessSettings(context)
                    } else {
                        val total = successCount + pendingDeleteList.size
                        val msg = if (total == 1) "Archivo protegido en la Bóveda" else "$total archivos protegidos en la Bóveda"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    refreshItems()
                    val updated = mediaRepository?.loadVideoFiles() ?: emptyList()
                    onVideosChanged?.invoke(updated)
                }
            } else if (successCount > 0) {
                val msg = if (successCount == 1) "Archivo ocultado de la galería y protegido en Bóveda" else "$successCount archivos ocultados de la galería y protegidos en Bóveda"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                refreshItems()
                val updated = mediaRepository?.loadVideoFiles() ?: emptyList()
                onVideosChanged?.invoke(updated)
            }
        }
    }

    // System Media Pickers (Fallback / secondary option)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        hideFromPickerUris(uris, isVideo = true)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        hideFromPickerUris(uris, isVideo = false)
    }

    if (!isUnlocked) {
        if (isCalculatorCamouflage && isPinSet) {
            // CALCULATOR CAMOUFLAGE LOCK SCREEN
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color(0xFF0B0F19))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Top discreet header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        vaultManager.lock()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Salir", tint = Color(0xFFC5D2E0))
                    }
                    Text(
                        text = "Calculadora",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isBiometricAvailable && vaultManager.isBiometricEnabled()) {
                            IconButton(onClick = { triggerBiometrics() }) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "Huella",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        IconButton(onClick = {
                            isCalculatorCamouflage = false
                            vaultPrefs.edit().putBoolean("vault_calculator_camouflage", false).apply()
                            Toast.makeText(context, "Modo Bóveda con PIN", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Modo PIN Clásico",
                                tint = Color(0xFFA9BEE3),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Calculator Display
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (calcExpression.isNotBlank()) {
                        Text(
                            text = calcExpression,
                            fontSize = 18.sp,
                            color = Color(0xFFC5D2E0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = calcDisplay,
                        fontSize = if (calcDisplay.length > 8) 36.sp else 48.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Keypad Grid (5 rows x 4 columns)
                val calcRows = listOf(
                    listOf("C","+/-","%","÷"),
                    listOf("7","8","9","×"),
                    listOf("4","5","6","-"),
                    listOf("1","2","3","+"),
                    listOf("0",".","DEL","=")
                )

                calcRows.forEach { rowKeys ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowKeys.forEach { key ->
                            val isOperator = key in listOf("÷","×","-","+")
                            val isEqual = key == "="
                            val isAction = key in listOf("C","+/-","%","DEL")

                            val btnBg = when {
                                isEqual -> Color(0xFF8B5CF6)
                                isOperator -> Color(0xFF0284C7)
                                isAction -> Color(0xFF334155)
                                else -> Color(0xFF1E293B)
                            }

                            val btnTextColor = when {
                                isEqual || isOperator -> Color.White
                                isAction -> Color(0xFFE2E8F0)
                                else -> Color.White
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.18f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(btnBg)
                                    .clickable {
                                        when (key) {
                                            "C" -> {
                                                calcDisplay = "0"
                                                calcExpression = ""
                                                calcPendingOp = null
                                                calcShouldClearOnNextDigit = false
                                            }
                                            "DEL" -> {
                                                if (calcDisplay.length > 1) {
                                                    calcDisplay = calcDisplay.dropLast(1)
                                                } else {
                                                    calcDisplay = "0"
                                                }
                                            }
                                            "+/-" -> {
                                                if (calcDisplay != "0") {
                                                    calcDisplay = if (calcDisplay.startsWith("-")) {
                                                        calcDisplay.removePrefix("-")
                                                    } else {
                                                        "-$calcDisplay"
                                                    }
                                                }
                                            }
                                            "%" -> {
                                                val v = calcDisplay.toDoubleOrNull() ?: 0.0
                                                val res = v / 100.0
                                                calcDisplay = if (res % 1.0 == 0.0) res.toLong().toString() else res.toString()
                                            }
                                            in listOf("÷","×","-","+") -> {
                                                calcExpression = "$calcDisplay $key"
                                                calcPendingOp = key
                                                calcShouldClearOnNextDigit = true
                                            }
                                            "=" -> {
                                                // SECRET PIN UNLOCK VERIFICATION
                                                val candidate = calcDisplay.trim()
                                                if (vaultManager.verifyPin(candidate)) {
                                                    isUnlocked = true
                                                    calcDisplay = "0"
                                                    calcExpression = ""
                                                    calcPendingOp = null
                                                    Toast.makeText(context, "Bóveda Desbloqueada", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    // Evaluate regular math
                                                    if (calcPendingOp != null && calcExpression.isNotBlank()) {
                                                        val num1 = calcExpression.split("").firstOrNull()?.toDoubleOrNull() ?: 0.0
                                                        val num2 = calcDisplay.toDoubleOrNull() ?: 0.0
                                                        val result = when (calcPendingOp) {
                                                            "+" -> num1 + num2
                                                            "-" -> num1 - num2
                                                            "×" -> num1 * num2
                                                            "÷" -> if (num2 != 0.0) num1 / num2 else Double.NaN
                                                            else -> num2
                                                        }
                                                        calcExpression = "$calcExpression $calcDisplay ="
                                                        calcDisplay = if (result.isNaN() || result.isInfinite()) "Error"
                                                        else if (result % 1.0 == 0.0) result.toLong().toString()
                                                        else String.format(java.util.Locale.US, "%.4f", result).trimEnd('0').trimEnd('.')
                                                        calcPendingOp = null
                                                        calcShouldClearOnNextDigit = true
                                                    }
                                                }
                                            }
                                            "." -> {
                                                if (calcShouldClearOnNextDigit) {
                                                    calcDisplay = "0."
                                                    calcShouldClearOnNextDigit = false
                                                } else if (!calcDisplay.contains(".")) {
                                                    calcDisplay += "."
                                                }
                                            }
                                            else -> {
                                                if (calcShouldClearOnNextDigit || calcDisplay == "0") {
                                                    calcDisplay = key
                                                    calcShouldClearOnNextDigit = false
                                                } else if (calcDisplay.length < 12) {
                                                    calcDisplay += key
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (key == "DEL") {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "Borrar",
                                        tint = btnTextColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text(
                                        text = key,
                                        fontSize = if (key in listOf("÷","×","-","+","=")) 24.sp else 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = btnTextColor
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            return
        }

        // PIN LOCK / SETUP SCREEN
        Column(
            modifier = modifier
                .fillMaxSize()
                // Base opaca: evita que la pantalla anterior se transparente bajo el
                // degradado (el primer color del gradient tiene alpha 0.22).
                .background(MaterialTheme.colorScheme.background)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .statusBarsPadding()
        ) {
            // Top Bar with Back Button, Title, and Camouflage Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    vaultManager.lock()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Color(0xFF8B5CF6),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Bóveda Privada",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.weight(1f))
                if (isPinSet) {
                    IconButton(
                        onClick = {
                            isCalculatorCamouflage = true
                            vaultPrefs.edit().putBoolean("vault_calculator_camouflage", true).apply()
                            Toast.makeText(context, "Camuflaje de Calculadora Activado. Ingresa tu PIN y presiona '=' para entrar.", Toast.LENGTH_LONG).show()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = "Activar camuflaje de calculadora",
                            tint = Color(0xFF38BDF8)
                        )
                    }
                }
            }

            // PIN Lock / Setup Content Centered in Remaining Space
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Glowing Shield / Lock Icon
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Bóveda Privada DaVE",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (!isPinSet) {
                        if (setupStep == 0) "Crea una clave de 4 dígitos para proteger tus fotos y videos"
                        else "Confirma tu clave de 4 dígitos"
                    } else {
                        if (isBiometricAvailable && vaultManager.isBiometricEnabled()) {
                            "Ingresa tu clave de 4 dígitos o usa tu huella dactilar"
                        } else {
                            "Ingresa tu clave de 4 dígitos para desbloquear"
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFC5D2E0),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(30.dp))

                // 4 PIN Dots Indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 4) {
                        val isFilled = enteredPin.length > i
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .shadow(2.5.dp, CircleShape, spotColor = if (isFilled) Color(0xFF38BDF8).copy(alpha = 0.5f) else Color.Black)
                                .clip(CircleShape)
                                .background(
                                    if (isFilled) Color(0xFF38BDF8)
                                    else Color(0xFF1E293B)
                                )
                        )
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(36.dp))

                // Numeric Keypad (0-9 + Backspace)
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val useBioKey = isPinSet && isBiometricAvailable && vaultManager.isBiometricEnabled()
                    val keyRows = listOf(
                        listOf("1","2","3"),
                        listOf("4","5","6"),
                        listOf("7","8","9"),
                        listOf(if (useBioKey) "BIO" else "C","0","DEL")
                    )

                    keyRows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { digit ->
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .shadow(
                                            6.dp,
                                            CircleShape,
                                            spotColor = if (digit == "BIO") Color(0xFF38BDF8).copy(alpha = 0.45f) else Color.Black
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            Brush.verticalGradient(
                                                if (digit in listOf("C","DEL","BIO")) listOf(Color(0xFF261D3B), Color(0xFF140E24))
                                                else listOf(Color(0xFF1E2840), Color(0xFF101524))
                                            )
                                        )
                                        .clickable {
                                            when (digit) {
                                                "BIO" -> {
                                                    triggerBiometrics()
                                                }
                                                "C" -> {
                                                    enteredPin = ""
                                                    errorMessage = null
                                                }
                                                "DEL" -> {
                                                    if (enteredPin.isNotEmpty()) {
                                                        enteredPin = enteredPin.dropLast(1)
                                                        errorMessage = null
                                                    }
                                                }
                                                else -> {
                                                    if (enteredPin.length < 4) {
                                                        enteredPin += digit
                                                        errorMessage = null
                                                        if (enteredPin.length == 4) {
                                                            // Evaluate PIN
                                                            if (!isPinSet) {
                                                                if (setupStep == 0) {
                                                                    setupFirstPin = enteredPin
                                                                    setupStep = 1
                                                                    enteredPin = ""
                                                                } else {
                                                                    if (enteredPin == setupFirstPin) {
                                                                        vaultManager.setPin(enteredPin)
                                                                        isPinSet = true
                                                                        isUnlocked = true
                                                                        Toast.makeText(context, "Clave configurada exitosamente", Toast.LENGTH_SHORT).show()
                                                                    } else {
                                                                        errorMessage = "Las claves no coinciden. Intenta de nuevo."
                                                                        setupStep = 0
                                                                        setupFirstPin = ""
                                                                        enteredPin = ""
                                                                    }
                                                                }
                                                            } else {
                                                                if (vaultManager.verifyPin(enteredPin)) {
                                                                    isUnlocked = true
                                                                } else {
                                                                    errorMessage = "Clave incorrecta"
                                                                    enteredPin = ""
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (digit) {
                                        "DEL" -> {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = "Borrar",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        "BIO" -> {
                                            Icon(
                                                imageVector = Icons.Default.Fingerprint,
                                                contentDescription = "Huella Digital",
                                                tint = Color(0xFF38BDF8),
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = digit,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
} else {
        // UNLOCKED VAULT GALLERY
        val hiddenVideos = remember(vaultItems) { vaultItems.filter { it.isVideo } }
        val hiddenPhotos = remember(vaultItems) { vaultItems.filter { !it.isVideo } }

        Scaffold(
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            vaultManager.lock()
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Bóveda Privada",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Calculator Camouflage Toggle
                        IconButton(
                            onClick = {
                                isCalculatorCamouflage = !isCalculatorCamouflage
                                vaultPrefs.edit().putBoolean("vault_calculator_camouflage", isCalculatorCamouflage).apply()
                                val msg = if (isCalculatorCamouflage) "Camuflaje de Calculadora ACTIVADO: Se abrirá como calculadora al salir" else "Modo Bóveda Normal activado"
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Calculate,
                                contentDescription = "Camuflaje de Calculadora",
                                tint = if (isCalculatorCamouflage) Color(0xFF38BDF8) else Color(0xFFA9BEE3)
                            )
                        }

                        // Lock Button to re-lock immediately
                        IconButton(
                            onClick = {
                                isUnlocked = false
                                enteredPin = ""
                                Toast.makeText(context, "Bóveda bloqueada", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = "Bloquear", tint = Color(0xFFEC4899))
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        val isVideo = (selectedTab == 0)
                        inAppPickerIsVideo = isVideo
                        selectedMediaIds = emptySet()
                        pickerSearchQuery = ""
                        showInAppPicker = true
                        scope.launch {
                            isDeviceMediaLoading = true
                            val loaded = if (isVideo) {
                                mediaRepository?.loadVideoFiles() ?: availableVideos
                            } else {
                                mediaRepository?.loadPhotoFiles() ?: emptyList()
                            }
                            deviceMediaList = loaded
                            isDeviceMediaLoading = false
                        }
                    },
                    containerColor = Color(0xFF8B5CF6),
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedTab == 0) "+ Ocultar Videos" else "+ Ocultar Fotos",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // Tabs: Videos vs Photos
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color(0xFF13182E),
                    contentColor = Color(0xFF38BDF8)
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "Videos Ocultos (${hiddenVideos.size})",
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "Fotos Ocultas (${hiddenPhotos.size})",
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    )
                }

                // Storage Permission banner if not granted on Android 11+ and not dismissed
                if (!vaultManager.hasAllFilesAccess() && !isBannerDismissed) {
                    androidx.compose.material3.Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable { vaultManager.openAllFilesAccessSettings(context) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Permiso de Archivos Opcional", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("Toca aquí si deseas que DaVE borre automáticamente los videos de la galería al guardarlos.", color = Color(0xFFC5D2E0), fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = {
                                    isBannerDismissed = true
                                    vaultPrefs.edit().putBoolean("vault_banner_dismissed", true).apply()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    val currentList = if (selectedTab == 0) hiddenVideos else hiddenPhotos

                    if (currentList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Default.Videocam else Icons.Default.Image,
                                    contentDescription = null,
                                    tint = Color(0xFF8B5CF6).copy(alpha = 0.4f),
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (selectedTab == 0) "No tienes videos ocultos aún." else "No tienes fotos ocultas aún.",
                                    color = Color(0xFFC5D2E0),
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Usa el botón + para ocultar archivos de tu galería",
                                    color = Color(0xFFA9BEE3),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 140.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(currentList, key = { it.id }) { item ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .shadow(5.dp, RoundedCornerShape(16.dp))
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF1E2840), Color(0xFF0F1524))
                                            )
                                        )
                                        .clickable {
                                            if (item.isVideo) {
                                                // Play in Video Player
                                                val media = MediaModel(
                                                    id = item.id.hashCode().toLong(),
                                                    title = item.name,
                                                    artist = "Bóveda Oculta",
                                                    album = "Privado",
                                                    duration = 0,
                                                    uri = Uri.fromFile(item.file),
                                                    isVideo = true,
                                                    path = item.file.absolutePath
                                                )
                                                onPlayHiddenVideo(media)
                                            } else {
                                                previewPhotoItem = item
                                            }
                                        }
                                ) {
                                    if (item.isVideo) {
                                        // Video preview
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            VideoThumbnail(
                                                video = MediaModel(
                                                    id = item.id.hashCode().toLong(),
                                                    title = item.name,
                                                    artist = "",
                                                    album = "",
                                                    duration = 0,
                                                    uri = Uri.fromFile(item.file),
                                                    path = item.file.absolutePath,
                                                    isVideo = true
                                                ),
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.6f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = "Reproducir",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        // Photo preview
                                        AsyncImage(
                                            model = item.file,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    // Item Options Button
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable { selectedItemForMenu = item },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LockOpen,
                                            contentDescription = "Opciones",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Title banner at bottom
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.75f))
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = item.name,
                                            fontSize = 11.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Item Action Dialog (Restore / Delete)
    if (selectedItemForMenu != null) {
        val item = selectedItemForMenu!!
        AlertDialog(
            onDismissRequest = { selectedItemForMenu = null },
            title = { Text(item.name, fontWeight = FontWeight.Bold, maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(
                        onClick = {
                            itemToRestoreWithPin = item
                            restorePinEntered = ""
                            restorePinError = null
                            selectedItemForMenu = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = Color(0xFF38BDF8))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Desocultar (Restaurar a Galería)", color = Color.White)
                        }
                    }

                    TextButton(
                        onClick = {
                            scope.launch {
                                val ok = vaultManager.deletePermanently(item)
                                if (ok) {
                                    Toast.makeText(context, "Eliminado definitivamente", Toast.LENGTH_SHORT).show()
                                    refreshItems()
                                }
                                selectedItemForMenu = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Eliminar definitivamente", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectedItemForMenu = null }) {
                    Text("Cerrar")
                }
            },
            containerColor = Color(0xFF13182E),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // PIN Confirmation Dialog to Restore Media back to Public Gallery
    if (itemToRestoreWithPin != null) {
        val item = itemToRestoreWithPin!!
        AlertDialog(
            onDismissRequest = { itemToRestoreWithPin = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Confirmar con Clave", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Ingresa tu clave de 4 dígitos para restaurar \"${item.name}\" a tu galería principal:",
                        fontSize = 13.sp,
                        color = Color(0xFFC5D2E0),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // PIN Dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 0 until 4) {
                            val isFilled = i < restorePinEntered.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .shadow(2.dp, CircleShape, spotColor = if (isFilled) Color(0xFF38BDF8).copy(alpha = 0.5f) else Color.Black)
                                    .clip(CircleShape)
                                    .background(
                                        if (isFilled) Color(0xFF38BDF8)
                                        else Color(0xFF334155)
                                    )
                            )
                        }
                    }

                    if (restorePinError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = restorePinError!!,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Mini Keypad
                    val keys = listOf(
                        listOf("1","2","3"),
                        listOf("4","5","6"),
                        listOf("7","8","9"),
                        listOf("C","0","⌫")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        keys.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                row.forEach { key ->
                                    Button(
                                        onClick = {
                                            restorePinError = null
                                            when (key) {
                                                "C" -> restorePinEntered =""
                                                "⌫" -> if (restorePinEntered.isNotEmpty()) restorePinEntered = restorePinEntered.dropLast(1)
                                                else -> {
                                                    if (restorePinEntered.length < 4) {
                                                        restorePinEntered += key
                                                        if (restorePinEntered.length == 4) {
                                                            val verified = vaultManager.verifyPin(restorePinEntered)
                                                            if (verified && !vaultManager.isDecoyMode) {
                                                                scope.launch {
                                                                    isLoading = true
                                                                    val ok = vaultManager.restoreMedia(item)
                                                                    isLoading = false
                                                                    if (ok) {
                                                                        Toast.makeText(context, "Archivo restaurado en tu galería", Toast.LENGTH_SHORT).show()
                                                                        refreshItems()
                                                                    } else {
                                                                        Toast.makeText(context, "Error al restaurar archivo", Toast.LENGTH_SHORT).show()
                                                                    }
                                                                    itemToRestoreWithPin = null
                                                                }
                                                            } else {
                                                                if (vaultManager.isDecoyMode) vaultManager.lock()
                                                                restorePinError = "Clave incorrecta"
                                                                restorePinEntered = ""
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(46.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF1E293B)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(key, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { itemToRestoreWithPin = null }) {
                    Text("Cancelar", color = Color(0xFFC5D2E0))
                }
            },
            containerColor = Color(0xFF13182E),
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Fullscreen Photo Viewer Dialog
    if (previewPhotoItem != null) {
        AlertDialog(
            onDismissRequest = { previewPhotoItem = null },
            confirmButton = {},
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = previewPhotoItem!!.file,
                        contentDescription = previewPhotoItem!!.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            containerColor = Color.Black,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // In-App Multi-Selection Media Picker (Direct device access for 100% guaranteed gallery removal)
    if (showInAppPicker) {
        Dialog(
            onDismissRequest = { showInAppPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val filteredMedia = remember(deviceMediaList, pickerSearchQuery) {
                if (pickerSearchQuery.isBlank()) deviceMediaList
                else deviceMediaList.filter {
                    it.title.contains(pickerSearchQuery, ignoreCase = true) ||
                    it.folderName.contains(pickerSearchQuery, ignoreCase = true)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF090D1A))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showInAppPicker = false },
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color(0xFF1E293B), CircleShape)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (inAppPickerIsVideo) "Ocultar Videos en Bóveda" else "Ocultar Fotos en Bóveda",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Elige los archivos que desaparecerán de tu galería",
                                fontSize = 11.sp,
                                color = Color(0xFFC5D2E0)
                            )
                        }
                    }

                    // Search Field
                    OutlinedTextField(
                        value = pickerSearchQuery,
                        onValueChange = { pickerSearchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        placeholder = {
                            Text(
                                if (inAppPickerIsVideo) "Buscar video o carpeta..." else "Buscar foto...",
                                color = Color(0xFFA9BEE3),
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFFA9BEE3), modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (pickerSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { pickerSearchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Limpiar", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF8B5CF6),
                            unfocusedBorderColor = Color(0xFF1E293B),
                            focusedContainerColor = Color(0xFF13182E),
                            unfocusedContainerColor = Color(0xFF13182E),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    // Selection Controls & System Picker Switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                if (selectedMediaIds.size == filteredMedia.size && filteredMedia.isNotEmpty()) {
                                    selectedMediaIds = emptySet()
                                } else {
                                    selectedMediaIds = filteredMedia.map { it.id }.toSet()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedMediaIds.size == filteredMedia.size && filteredMedia.isNotEmpty()) Icons.Default.Close else Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (selectedMediaIds.size == filteredMedia.size && filteredMedia.isNotEmpty()) "Deseleccionar todos" else "Seleccionar todos (${filteredMedia.size})",
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        TextButton(
                            onClick = {
                                showInAppPicker = false
                                if (inAppPickerIsVideo) {
                                    videoPickerLauncher.launch("video/*")
                                } else {
                                    photoPickerLauncher.launch("image/*")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFFC5D2E0), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Explorador", color = Color(0xFFC5D2E0), fontSize = 12.sp)
                        }
                    }

                    // Media Grid
                    if (isDeviceMediaLoading) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Color(0xFF8B5CF6), strokeWidth = 3.dp)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text("Escaneando archivos...", color = Color(0xFFC5D2E0), fontSize = 13.sp)
                            }
                        }
                    } else if (filteredMedia.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    if (inAppPickerIsVideo) Icons.Default.Videocam else Icons.Default.Image,
                                    contentDescription = null,
                                    tint = Color(0xFF475569),
                                    modifier = Modifier.size(54.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (pickerSearchQuery.isNotBlank()) "Sin resultados para '$pickerSearchQuery'" else "No se encontraron archivos en la galería",
                                    color = Color(0xFFC5D2E0),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(if (inAppPickerIsVideo) 2 else 3),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 90.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredMedia, key = { it.id }) { item ->
                                val isSelected = selectedMediaIds.contains(item.id)
                                val sizeFormatted = if (item.size > 1024 * 1024) {
                                    "%.1f MB".format(item.size / (1024.0 * 1024.0))
                                } else if (item.size > 0L) {
                                    "%.0f KB".format(item.size / 1024.0)
                                } else ""

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(
                                            if (isSelected) 6.dp else 2.5.dp,
                                            RoundedCornerShape(14.dp),
                                            spotColor = if (isSelected) Color(0xFF38BDF8).copy(alpha = 0.45f) else Color.Black
                                        )
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                if (isSelected) listOf(Color(0xFF1E2A48), Color(0xFF0F1629))
                                                else listOf(Color(0xFF192136), Color(0xFF0E1322))
                                            )
                                        )
                                        .clickable {
                                            selectedMediaIds = if (isSelected) {
                                                selectedMediaIds - item.id
                                            } else {
                                                selectedMediaIds + item.id
                                            }
                                        }
                                ) {
                                    Column {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(if (inAppPickerIsVideo) 1.25f else 1f)
                                                .background(Color.Black)
                                        ) {
                                            if (inAppPickerIsVideo) {
                                                VideoThumbnail(
                                                    video = item,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                AsyncImage(
                                                    model = item.uri,
                                                    contentDescription = item.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }

                                            // Duration pill (if video)
                                            if (inAppPickerIsVideo && item.duration > 0L) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(6.dp)
                                                        .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = item.formattedDuration,
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            // Checkbox Indicator at top right
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.55f)
                                                    )
                                                    .border(
                                                        width = 1.5.dp,
                                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.8f),
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }

                                        // Item info below thumbnail
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                if (sizeFormatted.isNotBlank()) {
                                                    Text(
                                                        text = sizeFormatted,
                                                        color = Color(0xFFC5D2E0),
                                                        fontSize = 10.sp
                                                    )
                                                }
                                                if (item.folderName.isNotBlank()) {
                                                    Text(
                                                        text = item.folderName,
                                                        color = Color(0xFFA9BEE3),
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sticky Bottom Bar with Action Button
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xFF090D1A).copy(alpha = 0.95f), Color(0xFF090D1A))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    val count = selectedMediaIds.size
                    Button(
                        onClick = {
                            val selected = deviceMediaList.filter { selectedMediaIds.contains(it.id) }
                            showInAppPicker = false
                            hideMediaItems(selected, inAppPickerIsVideo)
                        },
                        enabled = count > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .shadow(if (count > 0) 10.dp else 0.dp, shape = RoundedCornerShape(14.dp), ambientColor = Color(0xFF8B5CF6)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF8B5CF6),
                            disabledContainerColor = Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = if (count > 0) Color.White else Color(0xFFA9BEE3))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (count == 0) "Selecciona archivos para ocultar" else "Ocultar y eliminar de la galería ($count)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (count > 0) Color.White else Color(0xFFA9BEE3)
                            )
                        }
                    }
                }
            }
        }
    }
}
