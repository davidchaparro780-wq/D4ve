package com.auraplayer.diagnostics

import java.io.File
import java.time.Instant

// Only fixed labels may enter the report. Never accept user text, URIs or logcat.
enum class Event(val label: String) {
    START("Inicio"), LIBRARY("Biblioteca"), DISCOVER("Explorar"), VIDEOS("Vídeos"),
    EQ("Ecualizador"), SETTINGS("Ajustes"), PLAYER("Reproductor"), OTHER("Otra pantalla"),
    FILTER("Filtro de vídeos"), SEARCH("Búsqueda en línea"), COVER("Buscar vídeo de portada"),
    CLIP("Buscar vídeo musical"), DOWNLOAD("Descargar vídeo"), REFRESH("Actualizar biblioteca"),
    PLAY("Reproducir vídeo"), FAILED("Operación fallida")
}

class Trail {
    @Volatile var screen = Event.START
    private val steps = ArrayDeque<Event>()

    @Synchronized fun record(event: Event) {
        if (steps.lastOrNull() == event) return
        if (steps.size == 12) steps.removeFirst()
        steps.addLast(event)
    }

    @Synchronized fun describe() = "Pantalla · ${screen.label}\nActividad · " +
        steps.joinToString(" → ") { it.label }
}

fun safeTrace(error: Throwable) = buildString {
    var next: Throwable? = error
    repeat(6) {
        val cause = next ?: return@buildString
        appendLine(cause.javaClass.name)
        for (frame in cause.stackTrace.take(32)) {
            appendLine("  at ${frame.className}.${frame.methodName}(SourceFile:${frame.lineNumber})")
        }
        next = cause.cause
    }
}.take(16000)

class CrashHistory(private val dir: File) {
    private val marker = File(dir, "pending")
    private fun files() = dir.listFiles().orEmpty().filter { it.extension == "txt" }
        .sortedByDescending { it.name }

    fun save(report: String, now: Long = System.currentTimeMillis()) {
        dir.mkdirs()
        val temp = File(dir, "report.tmp")
        temp.writeText("${Instant.ofEpochMilli(now)}\n${report.take(20000)}")
        check(temp.renameTo(File(dir, "$now.txt")))
        marker.createNewFile()
        files().drop(5).forEach { it.delete() }
    }

    fun reports() = files().take(5).map { it.readText() }
    fun pending() = marker.exists()
    fun acknowledge() { marker.delete() }
    fun clear() {
        files().forEach { it.delete() }
        File(dir, "report.tmp").delete()
        acknowledge()
    }
}
