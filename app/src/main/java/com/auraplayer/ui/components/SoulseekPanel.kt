package com.auraplayer.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.auraplayer.data.repository.SoulseekHub

@Composable
internal fun SoulseekPanel(close: () -> Unit) {
    val hub = SoulseekHub
    val queue by hub.queue.collectAsState()
    val messages by hub.messages.collectAsState()
    val unread by hub.unread.collectAsState()
    val folders by hub.folders.collectAsState()
    val status by hub.status.collectAsState()
    val connected by hub.connected.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(tab, unread) { if (tab == 1) hub.unread.value = 0 }
    var peer by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        if (it != null) hub.addFolder(it)
    }
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().heightIn(max = 580.dp).padding(12.dp)) {
                Text("Soulseek P2P", style = MaterialTheme.typography.titleLarge)
                Text(status, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { if (connected) hub.disconnect() else hub.connect() }) {
                        Text(if (connected) "Desconectar" else "Conectar")
                    }
                    TextButton(onClick = close) { Text("Cerrar") }
                }
                TabRow(selectedTabIndex = tab) {
                    listOf("Cola", if (unread > 0) "Chat ($unread)" else "Chat", "Compartir").forEachIndexed { i, label ->
                        Tab(selected = i == tab, onClick = { tab = i }, text = { Text(label) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                when (tab) {
                    0 -> LazyColumn {
                        if (queue.isEmpty()) item { Text("Descarga una canción de Soulseek desde Descubrir.") }
                        items(queue, key = { it.track.id }) { entry ->
                            val id = entry.track.id
                            Text(entry.track.title, style = MaterialTheme.typography.titleSmall)
                            Text("${entry.state} · ${entry.percent}%", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(progress = { entry.percent / 100f }, modifier = Modifier.fillMaxWidth())
                            if (entry.state != "Guardando") Row {
                                val running = entry.state in listOf("En cola", "Descargando", "Conectando")
                                TextButton(onClick = { if (running) hub.pause(id) else hub.resume(id) }) {
                                    Text(if (running) "Pausar" else "Reanudar")
                                }
                                TextButton(onClick = { hub.remove(id) }) { Text("Quitar") }
                            }
                        }
                    }
                    1 -> {
                        OutlinedTextField(peer, { peer = it.take(80) }, label = { Text("Usuario") }, singleLine = true)
                        OutlinedTextField(draft, { draft = it.take(2000) }, label = { Text("Mensaje privado") }, maxLines = 3)
                        Button(enabled = connected && peer.isNotBlank() && draft.isNotBlank(), onClick = {
                            hub.send(peer, draft)
                            draft = ""
                        }) { Text("Enviar") }
                        LazyColumn { items(messages.asReversed()) { Text(it, Modifier.padding(vertical = 5.dp)) } }
                    }
                    else -> {
                        Text("Otros usuarios podrán consultar y descargar el audio de la carpeta y sus subcarpetas durante esta sesión.")
                        Button(onClick = { picker.launch(null) }) { Text("Compartir carpeta") }
                        TextButton(onClick = { hub.unshare() }) { Text("Dejar de compartir todo") }
                        LazyColumn { items(folders) { Text("${it.label} · ${it.files.size} archivos") } }
                    }
                }
            }
        }
    }
}
