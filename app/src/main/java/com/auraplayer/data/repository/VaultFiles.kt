package com.auraplayer.data.repository

import java.io.File
import java.io.InputStream
import java.io.OutputStream

internal object VaultFiles {
    fun hidden(path: String, marked: Set<String>): Boolean =
        path in marked || path.split('/').any { it == ".secure_vault" || it == ".dave_vault" }

    // Reserve a new name even for identical content. Cancellation must never own an older copy.
    fun reserve(dir: File, name: String, mirrors: List<File> = emptyList()): File {
        val original = File(name)
        val extension = original.extension.let { if (it.isEmpty()) "" else ".$it" }
        val occupied = (mirrors + dir).flatMap { it.list().orEmpty().asList() }
            .mapTo(hashSetOf()) { it.lowercase() }
        var index = 0
        while (true) {
            val candidate = if (index == 0) name else "${original.nameWithoutExtension}_$index$extension"
            index++
            if (candidate.lowercase() in occupied) continue
            val file = File(dir, candidate)
            if (file.createNewFile()) return file
        }
    }

    fun writeReserved(file: File, expected: Long, open: () -> InputStream) {
        try {
            val copied = open().use { input -> file.outputStream().use { input.copyTo(it) } }
            check(copied > 0 && (expected <= 0 || copied == expected) && file.length() == copied)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    fun cancelImport(primary: File, ownedMirror: File?) {
        if (ownedMirror != null && ownedMirror.exists()) check(ownedMirror.delete())
        check(primary.delete() || !primary.exists())
    }

    fun publish(source: File, open: () -> OutputStream?, publish: () -> Boolean, rollback: () -> Unit) {
        try {
            val expected = source.length()
            check(expected > 0)
            val copied = checkNotNull(open()).use { out -> source.inputStream().use { it.copyTo(out) } }
            check(copied == expected && publish())
        } catch (e: Exception) {
            rollback()
            throw e
        }
    }
}
