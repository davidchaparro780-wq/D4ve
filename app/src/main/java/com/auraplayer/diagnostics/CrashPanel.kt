package com.auraplayer.diagnostics

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CrashPanel() {
    val history = Diagnostics.history
    var show by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { pending = withContext(Dispatchers.IO) { history.pending() } }
    fun dismiss() {
        pending = false
        history.acknowledge()
    }
    if (pending) AlertDialog(
        onDismissRequest = { dismiss() },
        title = { Text("DaVE se cerró inesperadamente") },
        text = { Text("Guardamos un informe en este teléfono. Puedes revisarlo ahora o desde Ajustes.") },
        confirmButton = { TextButton(onClick = { dismiss(); show = true }) { Text("Revisar") } },
        dismissButton = { TextButton(onClick = { dismiss() }) { Text("Después") } }
    )
    if (show) Reports { show = false }
}

@Composable
fun Reports(close: () -> Unit) {
    val context = LocalContext.current
    val history = Diagnostics.history
    var reports by remember { mutableStateOf<List<String>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(deleting) {
        reports = withContext(Dispatchers.IO) {
            runCatching {
                if (deleting) history.clear()
                history.reports()
            }.getOrNull()
        }
        if (reports == null) {
            Toast.makeText(context, "No se pudo leer el historial", Toast.LENGTH_SHORT).show()
            close()
        }
        deleting = false
    }
    val list = reports.orEmpty()
    val report = list.getOrNull(index)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Informes de cierres") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(key(index) { rememberScrollState() })) {
                Text("Los últimos cinco informes se guardan solo aquí. Revisa el contenido antes de compartirlo.")
                if (report == null) Text(if (reports == null) "Cargando…" else "Sin informes")
                else {
                    Row {
                        TextButton(enabled = index > 0, onClick = { index-- }) { Text("Anterior") }
                        TextButton(enabled = index < list.lastIndex, onClick = { index++ }) { Text("Siguiente") }
                    }
                    Text("Informe ${index + 1} de ${list.size}")
                    Row {
                        TextButton(onClick = {
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                .setPrimaryClip(android.content.ClipData.newPlainText("DaVE", report))
                            Toast.makeText(context, "Informe copiado", Toast.LENGTH_SHORT).show()
                        }) { Text("Copiar") }
                        TextButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, report)
                            runCatching { context.startActivity(Intent.createChooser(send, "Compartir informe")) }
                                .onFailure { Toast.makeText(context, "Usa Copiar para enviar el informe", Toast.LENGTH_SHORT).show() }
                        }) { Text("Compartir") }
                    }
                    Text(report, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Cerrar") } },
        dismissButton = {
            if (report != null) TextButton(onClick = { index = 0; deleting = true }) { Text("Borrar todo") }
        }
    )
}
