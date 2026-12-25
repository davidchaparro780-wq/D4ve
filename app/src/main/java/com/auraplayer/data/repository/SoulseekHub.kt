package com.auraplayer.data.repository

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.auraplayer.data.model.OnlineTrack
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.UUID

internal data class QueueEntry(val track: OnlineTrack, val state: String, val percent: Int = 0)
internal data class SharedFolder(val label: String, val files: Map<String, SharedAudio>)

// Application lifetime. The durable queue is independent of the Discover composable.
@android.annotation.SuppressLint("StaticFieldLeak")
internal object SoulseekHub {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    @Volatile private var live: DirectSoulseek? = null
    private var account = ""
    private var secret = ""
    val connected = MutableStateFlow(false)
    val status = MutableStateFlow("Desconectado")
    val unread = MutableStateFlow(0)
    val messages = MutableStateFlow<List<String>>(emptyList())
    val folders = MutableStateFlow<List<SharedFolder>>(emptyList())
    val queue = MutableStateFlow<List<QueueEntry>>(emptyList())

    // applicationContext: contexto de aplicación guardado durante toda la vida del proceso.
    @android.annotation.SuppressLint("StaticFieldLeak")
    private lateinit var app: Context
    private var engine = java.lang.ref.WeakReference<DownloadEngine>(null)
    private val waiting = mutableMapOf<String, CompletableDeferred<String?>>()
    private var running: Job? = null
    private var active: String? = null
    private var generation = 0
    private var nextFolder = 1
    private val prefs get() = app.getSharedPreferences("soulseek_queue", Context.MODE_PRIVATE)

    private fun log(line: String) = messages.update { (it + line).takeLast(150) }

    suspend fun client(user: String, password: String): DirectSoulseek = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = live
            if (current != null && current.connected && user == account && password == secret) return@withLock current
            current?.close()
            if (user != account) {
                messages.value = emptyList()
                unread.value = 0
                if (account.isNotBlank()) folders.value = emptyList()
            }
            val client = DirectSoulseek(user, password)
            client.message = { from, text ->
                log("$from → tú · $text")
                unread.update { it + 1 }
            }
            client.disconnected = { error ->
                scope.launch {
                    if (live === client) {
                        connected.value = false
                        folders.value = emptyList()
                        generation++
                        status.value = error
                    }
                }
            }
            try {
                client.login()
                live = client
                account = user
                secret = password
                connected.value = true
                if (folders.value.isNotEmpty()) client.share(index())
                status.value = "En línea · $user"
                client
            } catch (e: Exception) {
                client.close()
                connected.value = false
                throw e
            }
        }
    }

    private fun action(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: Exception) { status.value = e.message ?: "Error de Soulseek" }
    }

    private suspend fun configured(): DirectSoulseek {
        val cfg = SettingsManager.getInstance(app)
        check(cfg.soulseekEnabled && cfg.soulseekMode == "direct") { "Activa P2P directo en Ajustes" }
        return client(cfg.soulseekUsername, cfg.soulseekPassword)
    }

    fun connect() = action { configured(); pump() }
    fun disconnect() {
        generation++
        folders.value = emptyList()
        active?.let { pause(it) }
        val pending = waiting.values.toList()
        waiting.clear()
        pending.forEach { it.complete("Desconectado") }
        queue.value = queue.value.map { if (it.state == "En cola") it.copy(state = "Pausa") else it }
        if (::app.isInitialized) persist()
        action {
            withContext(Dispatchers.IO) {
                lock.withLock {
                    live?.close()
                    live = null
                    secret = ""
                    connected.value = false
                    status.value = "Desconectado"
                }
            }
        }
    }

    fun send(to: String, text: String) = action {
        val session = configured()
        withContext(Dispatchers.IO) { session.chat(to.trim(), text.trim()) }
        log("Tú → $to · $text")
    }

    private fun index() = folders.value.flatMap { it.files.entries }.associate { it.key to it.value }

    fun addFolder(uri: Uri) = action {
        val epoch = generation
        val alias = "Audio ${nextFolder++}"
        status.value = "Leyendo carpeta…"
        val folder = withContext(Dispatchers.IO) {
            val root = checkNotNull(DocumentFile.fromTreeUri(app, uri))
            val files = mutableMapOf<String, SharedAudio>()
            fun scan(dir: DocumentFile, prefix: String, depth: Int) {
                require(depth <= 30) { "Demasiados niveles de carpetas" }
                for (entry in dir.listFiles()) {
                    val name = entry.name ?: continue
                    if (name.startsWith('.') || '/' in name || '\\' in name) continue
                    val path = "$prefix\\$name"
                    if (entry.isDirectory) scan(entry, path, depth + 1)
                    else if (entry.isFile && name.substringAfterLast('.').lowercase() in DirectSoulseek.formats) {
                        val size = entry.length()
                        if (size > 0) files[path] = SharedAudio(size) {
                            check(entry.length() == size)
                            checkNotNull(app.contentResolver.openInputStream(entry.uri))
                        }
                    }
                }
            }
            require(root.name?.startsWith('.') == false)
            scan(root, alias, 0)
            check(files.isNotEmpty()) { "Sin archivos de audio accesibles" }
            SharedFolder("$alias · ${root.name}", files)
        }
        if (epoch != generation) return@action
        val session = configured()
        if (epoch != generation) return@action
        folders.value += folder
        withContext(Dispatchers.IO) { session.share(index()) }
        status.value = "Compartiendo ${index().size} archivos"
    }

    fun unshare() {
        generation++
        folders.value = emptyList()
        action {
            withContext(Dispatchers.IO) { live?.takeIf { it.connected }?.share(emptyMap()) }
            status.value = "Sin carpetas compartidas"
        }
    }

    private fun partial(track: OnlineTrack) = File(app.noBackupFilesDir,
        "slsk-${UUID.nameUUIDFromBytes(track.audioUrl.toByteArray())}.part")

    fun attach(context: Context, downloads: DownloadEngine) {
        engine = java.lang.ref.WeakReference(downloads)
        if (::app.isInitialized) {
            pump()
            return
        }
        app = context.applicationContext
        val saved = runCatching { JSONArray(prefs.getString("jobs", "[]")) }.getOrElse { JSONArray() }
        queue.value = (0 until saved.length()).mapNotNull { i ->
            runCatching {
                val o = saved.getJSONObject(i)
                val track = OnlineTrack(o.getString("id"), o.getString("title"), o.getString("artist"),
                    o.getString("album"), o.getInt("duration"), o.getString("url"), "",
                    o.getString("format"), source = "Soulseek")
                val size = track.audioUrl.substringAfter("?size=").toLong()
                QueueEntry(track, "Pausa", (partial(track).length() * 100.0 / size).toInt())
            }.getOrNull()
        }
    }

    private fun persist() {
        val rows = JSONArray()
        queue.value.forEach { entry ->
            val t = entry.track
            rows.put(JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist)
                .put("album", t.album).put("duration", t.durationSec).put("url", t.audioUrl).put("format", t.format))
        }
        prefs.edit().putString("jobs", rows.toString()).apply()
    }

    fun enqueue(t: OnlineTrack): Deferred<String?> {
        // La cola y los esperadores se identifican por URL: dos resultados con el mismo
        // archivo pero distinto id deben compartir el mismo trabajo y no colgarse nunca.
        val result = waiting.getOrPut(t.audioUrl) { CompletableDeferred() }
        val existing = queue.value.firstOrNull { it.track.audioUrl == t.audioUrl }
        if (existing == null) {
            queue.value += QueueEntry(t, "En cola")
            persist()
        } else if (existing.track.id != active && existing.state == "Pausa") {
            state(existing.track.id, "En cola")
        }
        pump()
        return result
    }

    private fun state(id: String, text: String, pct: Int? = null) {
        queue.update { rows -> rows.map { if (it.track.id == id) it.copy(state = text, percent = pct ?: it.percent) else it } }
    }

    fun pause(id: String) {
        val item = queue.value.firstOrNull { it.track.id == id } ?: return
        state(id, "Pausa")
        waiting.remove(item.track.audioUrl)?.complete("En pausa")
        if (id == active) running?.cancel()
    }

    fun resume(id: String) {
        state(id, "En cola")
        pump()
    }

    fun remove(id: String) {
        val item = queue.value.find { it.track.id == id } ?: return
        if (active == id) {
            pause(id)
            val job = running
            scope.launch { job?.join(); remove(id) }
            return
        }
        waiting.remove(item.track.audioUrl)?.complete("Se quitó de la cola")
        partial(item.track).delete()
        queue.value = queue.value.filterNot { it.track.id == id }
        persist()
    }

    private fun pump() {
        if (active != null) return
        val track = queue.value.firstOrNull { it.state == "En cola" }?.track ?: return
        val downloads = engine.get() ?: return
        active = track.id
        running = scope.launch(start = CoroutineStart.LAZY) {
            try {
                state(track.id, "Conectando")
                val tmp = partial(track)
                val ref = track.audioUrl.removePrefix("slsk://")
                val file = PeerFile(URLDecoder.decode(ref.substringBefore('/'), "UTF-8"),
                    URLDecoder.decode(ref.substringAfter('/').substringBefore("?size="), "UTF-8"),
                    ref.substringAfter("?size=").toLong())
                require(file.size > 0 && tmp.length() <= file.size) { "Quita la descarga y vuelve a buscar" }
                if (tmp.length() < file.size) {
                    val session = configured()
                    runInterruptible(Dispatchers.IO) {
                        FileOutputStream(tmp, true).use { out ->
                            var previous = -1
                            session.download(file, out, { n, total ->
                                val pct = (n * 100.0 / total).toInt()
                                if (pct != previous) {
                                    previous = pct
                                    state(track.id, "Descargando", pct)
                                    downloads.soulseekProgress(track, pct)
                                }
                            }, tmp.length())
                        }
                    }
                }
                check(tmp.length() == file.size)
                state(track.id, "Guardando", 100)
                withContext(NonCancellable + Dispatchers.IO) { downloads.publishPeerFile(track, tmp) }
                tmp.delete()
                queue.value = queue.value.filterNot { it.track.id == track.id }
                persist()
                status.value = "Guardado · ${track.title}"
                waiting.remove(track.audioUrl)?.complete(null)
            } catch (e: CancellationException) {
                if (queue.value.find { it.track.id == track.id }?.state != "En cola") state(track.id, "Pausa")
                downloads.soulseekPaused(track)
                throw e
            } catch (e: Exception) {
                waiting.remove(track.audioUrl)?.complete(e.message ?: "Interrumpida")
                state(track.id, e.message ?: "Interrumpida")
                downloads.soulseekPaused(track)
            } finally {
                active = null
                running = null
                scope.launch { yield(); pump() }
            }
        }
        running?.start()
    }
}
