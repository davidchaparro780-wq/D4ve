package com.auraplayer.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.Charset

/**
 * Escritor físico de etiquetas ID3v2.3 en archivos MP3 sin dependencias externas.
 * Permite que los títulos, artistas, álbumes y carátulas editadas o limpiadas en DaVE Player
 * viajen permanentemente dentro del archivo de audio al transferirlo a una PC u otro móvil.
 */
object AudioTagWriter {

    private const val TAG = "AudioTagWriter"
    private val UTF16_LE = Charset.forName("UTF-16LE")

    fun writeTagsToFile(
        context: Context,
        songId: Long,
        filePath: String,
        title: String,
        artist: String,
        album: String,
        coverUri: Uri? = null,
        genre: String = "",
        year: String = ""
    ): Boolean {
        if (filePath.isBlank()) return false
        val file = File(filePath)
        if (!file.exists() || !file.canWrite()) {
            // Intentar actualizar al menos MediaStore si el archivo no permite escritura directa
            updateMediaStoreMetadata(context, songId, title, artist, album, year)
            return false
        }

        return try {
            if (file.extension.equals("mp3", ignoreCase = true)) {
                val coverBytes = loadCoverBytes(context, coverUri)
                writeId3v23ToMp3(file, title, artist, album, genre, year, coverBytes)
            }
            updateMediaStoreMetadata(context, songId, title, artist, album, year)
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            true
        } catch (t: Throwable) {
            AppLog.w(TAG, "No se pudo escribir tag físico en $filePath: ${t.message}")
            false
        }
    }

    private fun writeId3v23ToMp3(
        file: File,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: String,
        coverBytes: ByteArray?
    ) {
        val header = ByteArray(10)
        var audioOffset = 0L
        FileInputStream(file).use { fis ->
            val read = fis.read(header)
            if (read == 10 && header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
                val flags = header[5].toInt() and 0xFF
                val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                    ((header[7].toInt() and 0x7F) shl 14) or
                    ((header[8].toInt() and 0x7F) shl 7) or
                    (header[9].toInt() and 0x7F)
                val footerSize = if ((flags and 0x10) != 0) 10 else 0
                audioOffset = (10 + tagSize + footerSize).toLong().coerceAtMost(file.length())
            }
        }

        val framesOut = ByteArrayOutputStream()
        if (title.isNotBlank()) framesOut.write(buildTextFrame("TIT2", title))
        if (artist.isNotBlank()) framesOut.write(buildTextFrame("TPE1", artist))
        if (album.isNotBlank()) framesOut.write(buildTextFrame("TALB", album))
        if (genre.isNotBlank()) framesOut.write(buildTextFrame("TCON", genre))
        if (year.isNotBlank()) framesOut.write(buildTextFrame("TYER", year))
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            framesOut.write(buildApicFrame(coverBytes))
        }

        val frameBytes = framesOut.toByteArray()
        val padding = 256
        val totalTagSize = frameBytes.size + padding

        val tagHeader = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            3, 0, // ID3v2.3.0
            0,    // Flags
            ((totalTagSize shr 21) and 0x7F).toByte(),
            ((totalTagSize shr 14) and 0x7F).toByte(),
            ((totalTagSize shr 7) and 0x7F).toByte(),
            (totalTagSize and 0x7F).toByte()
        )

        val tempFile = File(file.parentFile, ".tmp_${file.name}_${System.currentTimeMillis()}")
        FileOutputStream(tempFile).use { fos ->
            fos.write(tagHeader)
            fos.write(frameBytes)
            fos.write(ByteArray(padding))
            FileInputStream(file).use { fis ->
                if (audioOffset > 0) {
                    var skipped = 0L
                    while (skipped < audioOffset) {
                        val s = fis.skip(audioOffset - skipped)
                        if (s <= 0) break
                        skipped += s
                    }
                }
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = fis.read(buf)
                    if (n <= 0) break
                    fos.write(buf, 0, n)
                }
            }
        }

        if (tempFile.exists() && tempFile.length() > tagHeader.size) {
            if (!file.delete() || !tempFile.renameTo(file)) {
                tempFile.copyTo(file, overwrite = true)
                tempFile.delete()
            }
        } else {
            tempFile.delete()
        }
    }

    internal fun buildTextFrame(frameId: String, text: String): ByteArray {
        val textBytes = text.toByteArray(UTF16_LE)
        // Encoding 0x01 (UTF-16 with BOM) + BOM (0xFF, 0xFE) + textBytes
        val payloadSize = 1 + 2 + textBytes.size
        val out = ByteArrayOutputStream(10 + payloadSize)
        out.write(frameId.toByteArray(Charsets.US_ASCII), 0, 4)
        out.write(intToBigEndian(payloadSize))
        out.write(0) // flags 1
        out.write(0) // flags 2
        out.write(0x01) // UTF-16 with BOM
        out.write(0xFF)
        out.write(0xFE)
        out.write(textBytes)
        return out.toByteArray()
    }

    private fun buildApicFrame(jpegBytes: ByteArray): ByteArray {
        val mime = "image/jpeg".toByteArray(Charsets.US_ASCII)
        // 1 (encoding=0) + mime + 1 (null) + 1 (picType=3 front cover) + 1 (empty desc null) + jpegBytes
        val payloadSize = 1 + mime.size + 1 + 1 + 1 + jpegBytes.size
        val out = ByteArrayOutputStream(10 + payloadSize)
        out.write("APIC".toByteArray(Charsets.US_ASCII), 0, 4)
        out.write(intToBigEndian(payloadSize))
        out.write(0)
        out.write(0)
        out.write(0x00) // ISO-8859-1
        out.write(mime)
        out.write(0x00)
        out.write(0x03) // Cover (front)
        out.write(0x00) // Empty description
        out.write(jpegBytes)
        return out.toByteArray()
    }

    private fun intToBigEndian(value: Int): ByteArray {
        return byteArrayOf(
            ((value shr 24) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
    }

    private fun loadCoverBytes(context: Context, coverUri: Uri?): ByteArray? {
        if (coverUri == null || coverUri == Uri.EMPTY) return null
        return try {
            context.contentResolver.openInputStream(coverUri)?.use { it.readBytes() }
        } catch (_: Throwable) {
            null
        }
    }

    private fun updateMediaStoreMetadata(
        context: Context,
        songId: Long,
        title: String,
        artist: String,
        album: String,
        year: String = ""
    ) {
        if (songId <= 0L) return
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.ALBUM, album)
                year.toIntOrNull()?.let { put(MediaStore.Audio.Media.YEAR, it) }
            }
            val uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId.toString())
            context.contentResolver.update(uri, values, null, null)
        } catch (_: Throwable) {}
    }
}
