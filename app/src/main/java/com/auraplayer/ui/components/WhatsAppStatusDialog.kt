package com.auraplayer.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.TextButton
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.auraplayer.data.repository.WhatsAppStatusItem
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.data.repository.WhatsAppStatusManager
import com.auraplayer.util.AppLog
import com.auraplayer.util.findActivity
import kotlinx.coroutines.launch

@Composable
fun WhatsAppStatusDialog(
    onDismiss: () -> Unit,
    onPlayVideo: ((WhatsAppStatusItem) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() as? ComponentActivity }

    var statuses by remember { mutableStateOf<List<WhatsAppStatusItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    // 0: Recientes 24h, 1: Todos, 2: Videos, 3: Fotos
    var selectedFilter by remember { mutableIntStateOf(0) }
    var savedSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isBatchSaving by remember { mutableStateOf(false) }
    var batchProgress by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }
    var previewItem by remember { mutableStateOf<WhatsAppStatusItem?>(null) }
    var debugReport by remember { mutableStateOf("") }
    var showDebugReport by remember { mutableStateOf(false) }

    val isAndroid11Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    var hasStoragePermission by remember {
        mutableStateOf(
            if (isAndroid11Plus) {
                Environment.isExternalStorageManager()
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    var hasSaf by remember { mutableStateOf(WhatsAppStatusManager.hasSafAccess(context)) }

    var isCurrentlyLoading by remember { mutableStateOf(false) }

    fun load() {
        if (isCurrentlyLoading) return
        isCurrentlyLoading = true
        isLoading = true
        scope.launch {
            try {
                val reportLines = StringBuilder()
                val loaded = WhatsAppStatusManager.getStatuses(context) { line ->
                    reportLines.appendLine(line)
                }
                debugReport = reportLines.toString().ifBlank { "Sin líneas de diagnóstico" }
                statuses = loaded
            } catch (e: Throwable) {
                AppLog.e("WhatsAppStatusDialog", "Error cargando estados", e)
            } finally {
                isLoading = false
                isCurrentlyLoading = false
            }
        }
    }

    // Observador de Ciclo de Vida: al regresar de Ajustes o de WhatsApp, recargar automáticamente
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasStoragePermission = if (isAndroid11Plus) {
                    Environment.isExternalStorageManager()
                } else {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                }
                hasSaf = WhatsAppStatusManager.hasSafAccess(context)
                load()
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                try {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                } catch (_: SecurityException) {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                WhatsAppStatusManager.saveTreeUri(context, uri)
                hasSaf = true
                Toast.makeText(context, "Carpeta de WhatsApp vinculada con éxito", Toast.LENGTH_SHORT).show()
                load()
            } catch (e: Exception) {
                Toast.makeText(context, "Error vinculando carpeta: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStoragePermission = granted
        if (granted) load()
    }

    LaunchedEffect(Unit) {
        load()
    }

    val recentStatuses = remember(statuses) { statuses.filter { it.isRecent24h } }
    val filteredList = remember(statuses, selectedFilter) {
        when (selectedFilter) {
            0 -> statuses.filter { it.isRecent24h }
            1 -> statuses
            2 -> statuses.filter { it.isVideo }
            3 -> statuses.filter { !it.isVideo }
            else -> statuses
        }
    }

    // Panel de diagnóstico: muestra exactamente qué carpetas se escanearon y qué se encontró
    if (showDebugReport) {
        Dialog(onDismissRequest = { showDebugReport = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ChamferShape(10.dp))
                    .background(DeathNoteColors.Void)
                    .border(1.dp, DeathNoteColors.ColdTeal.copy(alpha = 0.4f), ChamferShape(10.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Diagnóstico de escaneo",
                            color = DeathNoteColors.ColdTeal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("dave_status_debug", debugReport))
                        }) {
                            Text("Copiar", fontSize = 12.sp, color = DeathNoteColors.ColdTeal)
                        }
                    }
                    Text(
                        text = debugReport,
                        color = DeathNoteColors.Bone,
                        fontSize = 12.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(onClick = { showDebugReport = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Cerrar", color = DeathNoteColors.HoloWhite)
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeathNoteColors.Void)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(ChamferShape(7.dp))
                                .background(DeathNoteColors.ColdTeal),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = DeathNoteColors.HoloWhite, modifier = Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Estados de WhatsApp", fontFamily = DeathNoteHudFamily, color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                if (selectedFilter == 0) "Estados recientes de las últimas 24h" else "Guardar fotos y videos de tus contactos",
                                color = DeathNoteColors.ColdTeal,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row {
                        if (isAndroid11Plus) {
                            IconButton(
                                onClick = {
                                    WhatsAppStatusManager.clearSavedTreeUris(context)
                                    hasSaf = false
                                    try {
                                        val initialUri = WhatsAppStatusManager.getStatusesFolderInitialUri(isBusiness = false)
                                        safLauncher.launch(initialUri)
                                    } catch (_: Exception) {
                                        safLauncher.launch(null)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = "Cambiar Carpeta", tint = DeathNoteColors.Bone)
                            }
                        }
                        IconButton(onClick = {
                            load()
                            showDebugReport = true
                        }) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = "Diagnóstico de escaneo",
                                tint = DeathNoteColors.ColdTeal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { load() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Recargar", tint = DeathNoteColors.Bone)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = DeathNoteColors.HoloWhite)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Banner estilo Snaptube: Permiso de Acceso a Todos los Archivos
                if (!hasStoragePermission) {
                    var showSafAlternative by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(8.dp, ChamferShape(10.dp))
                            .clip(ChamferShape(10.dp))
                            .background(DeathNoteColors.Panel)
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(ChamferShape(7.dp))
                                    .background(DeathNoteColors.ColdTeal.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = DeathNoteColors.ColdTeal, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Permiso Requerido (Estilo Snaptube)",
                                    color = DeathNoteColors.HoloWhite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = if (isAndroid11Plus) {
                                        "Para detectar automáticamente los estados de WhatsApp como en Snaptube, activa el permiso 'Acceso a todos los archivos'."
                                    } else {
                                        "Se requiere permiso de lectura de almacenamiento para mostrar los estados de WhatsApp."
                                    },
                                    color = DeathNoteColors.Bone,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (isAndroid11Plus) {
                                    try {
                                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        try {
                                            val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Abre Ajustes > Permisos para conceder acceso", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                } else {
                                    legacyPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(38.dp),
                            shape = ChamferShape(7.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.ColdTeal)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isAndroid11Plus) "Activar Acceso a Todos los Archivos" else "Conceder Permiso de Almacenamiento",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        if (isAndroid11Plus) {
                            Spacer(modifier = Modifier.height(4.dp))
                            TextButton(
                                onClick = { showSafAlternative = !showSafAlternative },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    if (showSafAlternative) "Ocultar opción manual" else "¿Problemas con el permiso? Vincular con SAF",
                                    color = DeathNoteColors.Bone,
                                    fontSize = 12.sp
                                )
                            }

                            if (showSafAlternative) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            try {
                                                val initialUri = WhatsAppStatusManager.getStatusesFolderInitialUri(isBusiness = false)
                                                safLauncher.launch(initialUri)
                                            } catch (_: Exception) {
                                                safLauncher.launch(null)
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        shape = ChamferShape(6.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.PanelBorder),
                                        contentPadding = PaddingValues(horizontal = 4.dp)
                                    ) {
                                        Text("Vincular WhatsApp", fontSize = 12.sp, color = DeathNoteColors.HoloWhite)
                                    }
                                    Button(
                                        onClick = {
                                            try {
                                                val initialUri = WhatsAppStatusManager.getStatusesFolderInitialUri(isBusiness = true)
                                                safLauncher.launch(initialUri)
                                            } catch (_: Exception) {
                                                safLauncher.launch(null)
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        shape = ChamferShape(6.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.PanelBorder),
                                        contentPadding = PaddingValues(horizontal = 4.dp)
                                    ) {
                                        Text("Vincular Business", fontSize = 12.sp, color = DeathNoteColors.HoloWhite)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Chips de filtro con scroll horizontal
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == 0,
                        onClick = { selectedFilter = 0 },
                        label = {
                            Text(
                                text = "Recientes 24h (${recentStatuses.size})",
                                fontSize = 12.sp,
                                fontWeight = if (selectedFilter == 0) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeathNoteColors.ColdTeal.copy(alpha = 0.25f),
                            selectedLabelColor = DeathNoteColors.ColdTeal
                        )
                    )
                    FilterChip(
                        selected = selectedFilter == 1,
                        onClick = { selectedFilter = 1 },
                        label = { Text("Todos (${statuses.size})", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = selectedFilter == 2,
                        onClick = { selectedFilter = 2 },
                        label = { Text("Videos (${statuses.count { it.isVideo }})", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = selectedFilter == 3,
                        onClick = { selectedFilter = 3 },
                        label = { Text("Fotos (${statuses.count { !it.isVideo }})", fontSize = 12.sp) }
                    )
                }

                // Barra de resumen y Guardar Todos
                if (!isLoading && filteredList.isNotEmpty()) {
                    val unsavedInFilter = remember(filteredList, savedSet) {
                        filteredList.filter { !savedSet.contains(it.path) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filteredList.size} estados disponibles",
                            color = DeathNoteColors.Bone,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )

                        if (unsavedInFilter.isNotEmpty()) {
                            Button(
                                onClick = {
                                    if (isBatchSaving) return@Button
                                    isBatchSaving = true
                                    batchTotal = unsavedInFilter.size
                                    batchProgress = 0
                                    scope.launch {
                                        var successCount = 0
                                        val newlySaved = mutableSetOf<String>()
                                        unsavedInFilter.forEachIndexed { index, item ->
                                            batchProgress = index + 1
                                            val res = WhatsAppStatusManager.saveStatusToGallery(context, item)
                                            if (res.isSuccess) {
                                                successCount++
                                                newlySaved.add(item.path)
                                            }
                                        }
                                        savedSet = savedSet + newlySaved
                                        isBatchSaving = false
                                        if (successCount > 0) {
                                            Toast.makeText(context, "$successCount estados guardados en tu Galería", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "No se pudieron guardar los estados", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = !isBatchSaving,
                                shape = ChamferShape(7.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DeathNoteColors.ColdTeal,
                                    contentColor = Color.Black,
                                    disabledContainerColor = DeathNoteColors.PanelElevated,
                                    disabledContentColor = DeathNoteColors.Bone
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                if (isBatchSaving) {
                                    CircularProgressIndicator(
                                        color = DeathNoteColors.ColdTeal,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$batchProgress/$batchTotal",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Guardar todos (${unsavedInFilter.size})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(ChamferShape(6.dp))
                                    .background(DeathNoteColors.ColdTeal.copy(alpha = 0.12f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = DeathNoteColors.ColdTeal,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Todos guardados",
                                    color = DeathNoteColors.ColdTeal,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = DeathNoteColors.ColdTeal)
                    }
                } else if (filteredList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            if (selectedFilter == 0 && statuses.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(ChamferShape(7.dp))
                                        .background(DeathNoteColors.ColdTeal.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = DeathNoteColors.ColdTeal, modifier = Modifier.size(30.dp))
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text("Sin estados en las últimas 24h", color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Tienes ${statuses.size} estados en tu historial antiguo.\n\nWhatsApp solo descarga a tu celular los estados que abres y miras. Abre WhatsApp, mira los estados de tus contactos, y luego regresa aquí.",
                                    color = DeathNoteColors.Bone,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 18.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { WhatsAppStatusManager.openWhatsApp(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.ColdTeal),
                                    shape = ChamferShape(9.dp),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Icon(Icons.Default.PlayCircle, contentDescription = null, tint = DeathNoteColors.HoloWhite, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Abrir WhatsApp para Mirar Estados", color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { load() },
                                    shape = ChamferShape(9.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DeathNoteColors.ColdTeal),
                                    modifier = Modifier.fillMaxWidth().height(40.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ya los miré, Recargar Estados", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { selectedFilter = 1 },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DeathNoteColors.Bone),
                                    shape = ChamferShape(9.dp),
                                    modifier = Modifier.fillMaxWidth().height(38.dp)
                                ) {
                                    Text("Ver Historial Antiguo (${statuses.size})", fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(ChamferShape(7.dp))
                                        .background(DeathNoteColors.ColdTeal.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = DeathNoteColors.ColdTeal, modifier = Modifier.size(30.dp))
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text("No hay estados descargados aún", color = DeathNoteColors.HoloWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "WhatsApp solo guarda los estados en la memoria de tu teléfono cuando los abres y los miras completos en la app de WhatsApp.",
                                    color = DeathNoteColors.Bone,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 18.sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                // Fila de diagnóstico de conexión
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(ChamferShape(6.dp))
                                            .background(if (hasStoragePermission) DeathNoteColors.ColdTeal else DeathNoteColors.BloodRed)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            if (hasStoragePermission) "Acceso a Archivos: Activo" else "Acceso a Archivos: Inactivo",
                                            color = if (hasStoragePermission) DeathNoteColors.ColdTeal else DeathNoteColors.Bone,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = { WhatsAppStatusManager.openWhatsApp(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.ColdTeal),
                                    shape = ChamferShape(9.dp),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Icon(Icons.Default.PlayCircle, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Abrir WhatsApp para Mirar Estados", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                if (!hasStoragePermission) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = {
                                            if (isAndroid11Plus) {
                                                try {
                                                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                                        data = Uri.parse("package:${context.packageName}")
                                                    }
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {
                                                    try {
                                                        val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                                        context.startActivity(intent)
                                                    } catch (_: Exception) {
                                                        Toast.makeText(context, "Abre Ajustes > Permisos para conceder acceso", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            } else {
                                                legacyPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                                            }
                                        },
                                        shape = ChamferShape(9.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DeathNoteColors.Highlight),
                                        modifier = Modifier.fillMaxWidth().height(40.dp)
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Activar Acceso a Todos los Archivos", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedButton(
                                    onClick = { load() },
                                    shape = ChamferShape(9.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DeathNoteColors.Bone),
                                    modifier = Modifier.fillMaxWidth().height(38.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Recargar Estados", fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredList, key = { it.path }) { item ->
                            val isSaved = savedSet.contains(item.path)
                            WhatsAppStatusCard(
                                item = item,
                                isSaved = isSaved,
                                onSave = {
                                    scope.launch {
                                        val res = WhatsAppStatusManager.saveStatusToGallery(context, item)
                                        if (res.isSuccess) {
                                            savedSet = savedSet + item.path
                                            Toast.makeText(context, "Guardado en tu Galería", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Error al guardar: ${res.exceptionOrNull()?.message ?: ""}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onShare = {
                                    WhatsAppStatusManager.shareStatus(context, item)
                                },
                                onClick = {
                                    if (item.isVideo && onPlayVideo != null) {
                                        onPlayVideo(item)
                                    } else {
                                        previewItem = item
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal de Vista Previa en Pantalla Completa
    if (previewItem != null) {
        val pItem = previewItem!!
        val isItemSaved = savedSet.contains(pItem.path)

        Dialog(
            onDismissRequest = { previewItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.95f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                val previewThumb = remember(pItem.path) {
                    mutableStateOf(WhatsAppStatusManager.getCachedThumbnail(pItem.path))
                }
                LaunchedEffect(pItem.path) {
                    if (previewThumb.value == null) {
                        previewThumb.value = WhatsAppStatusManager.loadThumbnail(context, pItem)
                    }
                }

                // Imagen / Miniatura centrada
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 70.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewThumb.value
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ChamferShape(11.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else if (!pItem.isVideo) {
                        AsyncImage(
                            model = pItem.uri,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ChamferShape(11.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(ChamferShape(11.dp))
                                .background(DeathNoteColors.PanelElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = null,
                                tint = DeathNoteColors.ColdTeal,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }

                    if (pItem.isVideo) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(ChamferShape(7.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable {
                                    if (onPlayVideo != null) {
                                        previewItem = null
                                        onPlayVideo(pItem)
                                    } else {
                                        try {
                                            val playIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(pItem.uri, "video/*")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(playIntent, "Reproducir video"))
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "No hay reproductor de video disponible", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = "Reproducir",
                                tint = DeathNoteColors.ColdTeal,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }

                // Barra superior de cierre y título
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(ChamferShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (pItem.isVideo) "Video de Estado" else "Foto de Estado",
                            color = DeathNoteColors.HoloWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(
                        onClick = { previewItem = null },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(ChamferShape(7.dp))
                            .background(DeathNoteColors.HoloWhite.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = DeathNoteColors.HoloWhite)
                    }
                }

                // Barra inferior de acciones (Compartir y Descargar)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { WhatsAppStatusManager.shareStatus(context, pItem) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = ChamferShape(9.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DeathNoteColors.HoloWhite)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Compartir", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            if (isItemSaved) {
                                Toast.makeText(context, "Ya está guardado en tu Galería", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            scope.launch {
                                val res = WhatsAppStatusManager.saveStatusToGallery(context, pItem)
                                if (res.isSuccess) {
                                    savedSet = savedSet + pItem.path
                                    Toast.makeText(context, "Guardado en tu Galería", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Error al guardar", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = ChamferShape(9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isItemSaved) DeathNoteColors.ColdTeal else DeathNoteColors.ColdTeal
                        )
                    ) {
                        Icon(
                            imageVector = if (isItemSaved) Icons.Default.CheckCircle else Icons.Default.Download,
                            contentDescription = null,
                            tint = DeathNoteColors.HoloWhite,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isItemSaved) "Guardado" else "Descargar", fontWeight = FontWeight.Bold, color = DeathNoteColors.HoloWhite)
                    }
                }
            }
        }
    }
}

@Composable
private fun WhatsAppStatusCard(
    item: WhatsAppStatusItem,
    isSaved: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val thumbState = remember(item.path) {
        mutableStateOf(WhatsAppStatusManager.getCachedThumbnail(item.path))
    }
    LaunchedEffect(item.path) {
        if (thumbState.value == null) {
            thumbState.value = WhatsAppStatusManager.loadThumbnail(context, item)
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(0.75f)
            .shadow(8.dp, ChamferShape(10.dp))
            .clip(ChamferShape(10.dp))
            .background(DeathNoteColors.Panel)
            .clickable(onClick = onClick)
    ) {
        val thumb = thumbState.value
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else if (!item.isVideo) {
            AsyncImage(
                model = item.uri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        DeathNoteColors.Panel
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(ChamferShape(7.dp))
                            .background(DeathNoteColors.ColdTeal.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircle,
                            contentDescription = "Video",
                            tint = DeathNoteColors.ColdTeal,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Video",
                        color = DeathNoteColors.Bone,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Gradiente inferior para controles
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
        )

        // Indicador de video o foto en esquina superior izquierda
        Box(
            modifier = Modifier
                .padding(8.dp)
                .align(Alignment.TopStart)
                .clip(ChamferShape(5.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (item.isVideo) Icons.Default.PlayCircle else Icons.Default.Image,
                    contentDescription = null,
                    tint = if (item.isVideo) DeathNoteColors.ColdTeal else DeathNoteColors.Highlight,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (item.isVideo) "VIDEO" else "FOTO",
                    color = DeathNoteColors.HoloWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Indicador de tiempo / frescura en esquina superior derecha
        Box(
            modifier = Modifier
                .padding(8.dp)
                .align(Alignment.TopEnd)
                .clip(ChamferShape(5.dp))
                .background(
                    if (item.isRecent24h) DeathNoteColors.ColdTeal.copy(alpha = 0.9f)
                    else Color.Black.copy(alpha = 0.65f)
                )
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = item.getRelativeTimeSpan(),
                color = DeathNoteColors.HoloWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Botones inferiores: Compartir y Guardar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = "Compartir",
                    tint = DeathNoteColors.HoloWhite,
                    modifier = Modifier.size(18.dp)
                )
            }

            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSaved) DeathNoteColors.ColdTeal else DeathNoteColors.ColdTeal
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = ChamferShape(7.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Default.CheckCircle else Icons.Default.Download,
                    contentDescription = null,
                    tint = DeathNoteColors.HoloWhite,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isSaved) "Guardado" else "Guardar",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.HoloWhite
                )
            }
        }
    }
}
