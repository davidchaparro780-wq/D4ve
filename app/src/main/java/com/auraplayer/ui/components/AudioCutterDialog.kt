package com.auraplayer.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.OfflineMediaNaming
import com.auraplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

private const val TAG = "AudioCutterDialog"

@Composable
fun AudioCutterDialog(
    song: MediaModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val totalSec = remember(song.duration) {
        val s = (song.duration / 1000f).coerceAtLeast(10f)
        s
    }

    var startSec by remember { mutableFloatStateOf(0f) }
    var endSec by remember { mutableFloatStateOf(30f.coerceAtMost(totalSec)) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var isTrimming by remember { mutableStateOf(false) }

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                previewPlayer?.stop()
                previewPlayer?.release()
                previewPlayer = null
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo liberar el reproductor de vista previa", e)
            }
        }
    }

    // Monitor preview playback position to stop at endSec
    LaunchedEffect(isPreviewPlaying) {
        while (isActive && isPreviewPlaying) {
            val mp = previewPlayer
            if (mp != null) {
                try {
                    if (mp.currentPosition >= (endSec * 1000).toInt()) {
                        mp.pause()
                        mp.seekTo((startSec * 1000).toInt())
                        isPreviewPlaying = false
                    }
                } catch (_: Exception) {
                    isPreviewPlaying = false
                }
            }
            delay(200)
        }
    }

    fun playPreview() {
        try {
            if (previewPlayer == null) {
                previewPlayer = MediaPlayer().apply {
                    setDataSource(context, song.uri)
                    prepare()
                }
            }
            previewPlayer?.let { mp ->
                if (mp.isPlaying) {
                    mp.pause()
                    isPreviewPlaying = false
                } else {
                    mp.seekTo((startSec * 1000).toInt())
                    mp.start()
                    isPreviewPlaying = true
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo reproducir vista previa", Toast.LENGTH_SHORT).show()
            isPreviewPlaying = false
        }
    }

    fun checkWriteSettingsPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(context)) {
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:" + context.packageName)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                Toast.makeText(context, "Concede permiso para modificar ajustes del sistema", Toast.LENGTH_LONG).show()
                return false
            }
        }
        return true
    }

    fun applyRingtoneType(type: Int, label: String) {
        if (!checkWriteSettingsPermission()) return
        isTrimming = true
        scope.launch(Dispatchers.IO) {
            try {
                val isSubRange = startSec > 0.5f || endSec < (totalSec - 0.5f)
                val targetUri = if (isSubRange) {
                    val dir = getCutsDirectory(context)
                    val safeName = safeClipBaseName(song.title, "Tono")
                    val outExt = if (song.path.endsWith(".m4a", true)) "m4a" else "m4a"
                    val outFile = File(dir, "${safeName}_corte_${startSec.toInt()}s_${endSec.toInt()}s.$outExt")
                    if (!outFile.exists() || outFile.length() == 0L) {
                        trimAudioFile(context, song.uri, outFile, (startSec * 1000).toLong(), (endSec * 1000).toLong())
                    }
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
                    Uri.fromFile(outFile)
                } else {
                    song.uri
                }

                withContext(Dispatchers.Main) {
                    try {
                        RingtoneManager.setActualDefaultRingtoneUri(context, type, targetUri)
                        Toast.makeText(context, "¡'$label' actualizado con éxito!", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Error al fijar tono: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    } finally {
                        isTrimming = false
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isTrimming = false
                    Toast.makeText(context, "Error al procesar tono: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun exportTrimmedAudio() {
        isTrimming = true
        scope.launch(Dispatchers.IO) {
            try {
                val dir = getCutsDirectory(context)
                val safeName = safeClipBaseName(song.title, "Corte")
                val outExt = if (song.path.endsWith(".m4a", true)) "m4a" else "m4a"
                val outFile = File(dir, "${safeName}_corte_${startSec.toInt()}s_${endSec.toInt()}s.$outExt")

                trimAudioFile(context, song.uri, outFile, (startSec * 1000).toLong(), (endSec * 1000).toLong())

                android.media.MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)

                withContext(Dispatchers.Main) {
                    isTrimming = false
                    Toast.makeText(context, "Clip guardado en Música/DaVE_Cuts", Toast.LENGTH_LONG).show()
                    onDismiss()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isTrimming = false
                    Toast.makeText(context, "Error al recortar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isTrimming) onDismiss()
        },
        containerColor = Color(0xFF101422),
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ContentCut,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Cortador & Ringtone",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Song Title & Artist
                Text(
                    text = song.title,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 15.sp
                )
                Text(
                    text = "${song.artist} • Duración: ${formatSec(totalSec)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Time Indicator Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(4.dp, RoundedCornerShape(16.dp), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF1E2842),
                                    Color(0xFF101626)
                                )
                            )
                        )
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("INICIO", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(formatSec(startSec), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }

                        IconButton(
                            onClick = { playPreview() },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = if (isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Preescuchar",
                                tint = Color.White
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text("FIN (${formatSec(endSec - startSec)})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEC4899))
                            Text(formatSec(endSec), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Range Slider
                RangeSlider(
                    value = startSec..endSec,
                    onValueChange = { range ->
                        startSec = range.start
                        endSec = (range.endInclusive).coerceAtLeast(range.start + 3f)
                        previewPlayer?.seekTo((startSec * 1000).toInt())
                    },
                    valueRange = 0f..totalSec,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Quick Presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = startSec == 0f && endSec == 30f.coerceAtMost(totalSec),
                        onClick = {
                            startSec = 0f
                            endSec = 30f.coerceAtMost(totalSec)
                        },
                        label = { Text("0-30s", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary)
                    )
                    FilterChip(
                        selected = (endSec - startSec) <= 30.01f && (endSec - startSec) >= 29.5f,
                        onClick = {
                            endSec = (startSec + 30f).coerceAtMost(totalSec)
                            if (endSec - startSec < 30f && totalSec >= 30f) {
                                startSec = (endSec - 30f).coerceAtLeast(0f)
                            }
                        },
                        label = { Text("Estado WA (30s)", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF25D366),
                            selectedLabelColor = Color.Black
                        )
                    )
                    FilterChip(
                        selected = startSec == 30f && endSec == 60f.coerceAtMost(totalSec),
                        onClick = {
                            startSec = 30f.coerceAtMost(totalSec - 5f)
                            endSec = 60f.coerceAtMost(totalSec)
                        },
                        label = { Text("30-60s", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary)
                    )
                    FilterChip(
                        selected = startSec == 45f && endSec == 75f.coerceAtMost(totalSec),
                        onClick = {
                            startSec = 45f.coerceAtMost(totalSec - 5f)
                            endSec = 75f.coerceAtMost(totalSec)
                        },
                        label = { Text("Coro", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary)
                    )
                    FilterChip(
                        selected = startSec == 0f && endSec == totalSec,
                        onClick = {
                            startSec = 0f
                            endSec = totalSec
                        },
                        label = { Text("Todo", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Actions Grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { applyRingtoneType(RingtoneManager.TYPE_RINGTONE, "Tono de Llamada") },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PhoneInTalk, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Establecer como Tono de Llamada", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { applyRingtoneType(RingtoneManager.TYPE_ALARM, "Alarma") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Alarma", fontSize = 13.sp)
                        }

                        Button(
                            onClick = { applyRingtoneType(RingtoneManager.TYPE_NOTIFICATION, "Notificación") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4)),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Notificación", fontSize = 13.sp)
                        }
                    }

                    Button(
                        onClick = { exportTrimmedAudio() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isTrimming
                    ) {
                        if (isTrimming) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Guardando clip...", color = Color.White)
                        } else {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Guardar clip en DaVE_Cuts", color = Color.White)
                        }
                    }

                    Button(
                        onClick = {
                            isTrimming = true
                            scope.launch(Dispatchers.IO) {
                                try {
                                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVE_Cuts")
                                    if (!dir.exists()) dir.mkdirs()
                                    val safeName = safeClipBaseName(song.title, "Estado")
                                    val outExt = if (song.path.endsWith(".m4a", true)) "m4a" else "mp3"

                                    // Limit audio to maximum 30s strictly for WhatsApp Status
                                    val effectiveEnd = if (endSec - startSec > 30f) {
                                        startSec + 30f
                                    } else endSec

                                    val outFile = File(dir, "${safeName}_estado_wa_${startSec.toInt()}s_${effectiveEnd.toInt()}s.$outExt")
                                    if (!outFile.exists() || outFile.length() == 0L) {
                                        trimAudioFile(context, song.uri, outFile, (startSec * 1000).toLong(), (effectiveEnd * 1000).toLong())
                                    }
                                    android.media.MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
                                    val contentUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "audio/*"
                                        putExtra(Intent.EXTRA_STREAM, contentUri)
                                        putExtra(Intent.EXTRA_TEXT, "${song.title} - ${song.artist}")
                                        setPackage("com.whatsapp")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    withContext(Dispatchers.Main) {
                                        isTrimming = false
                                        try {
                                            context.startActivity(shareIntent)
                                            Toast.makeText(context, "Clip de 30s listo para tu Estado de WhatsApp", Toast.LENGTH_LONG).show()
                                        } catch (_: Exception) {
                                            shareIntent.setPackage(null)
                                            context.startActivity(Intent.createChooser(shareIntent, "Compartir Clip a WhatsApp"))
                                        }
                                        onDismiss()
                                    }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        isTrimming = false
                                        Toast.makeText(context, "Error al compartir: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isTrimming
                    ) {
                        Text("Compartir Estado en WhatsApp (30s)", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

private fun formatSec(seconds: Float): String {
    val totalSec = seconds.toInt().coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private fun getCutsDirectory(context: Context): File {
    val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DaVE_Cuts")
    if (!publicDir.exists()) publicDir.mkdirs()
    return if (publicDir.canWrite()) {
        publicDir
    } else {
        File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "DaVE_Cuts").apply { mkdirs() }
    }
}

/**
 * Native hardware-accelerated audio trimming using Android MediaExtractor and MediaMuxer.
 */
internal fun safeClipBaseName(title: String, fallback: String): String =
    OfflineMediaNaming.sanitizePart(title, fallback)
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .trim('_', '.')
        .take(80)
        .ifBlank { fallback }

private fun trimAudioFile(
    context: Context,
    srcUri: Uri,
    dstFile: File,
    startMs: Long,
    endMs: Long
) {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, srcUri, null)

        var trackIndex = -1
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                trackIndex = i
                break
            }
        }

        if (trackIndex < 0) {
            // Fallback: simple copy if format unrecognized
            context.contentResolver.openInputStream(srcUri)?.use { input ->
                dstFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return
        }

        extractor.selectTrack(trackIndex)
        val format = extractor.getTrackFormat(trackIndex)

        var muxer: MediaMuxer? = null
        try {
            muxer = MediaMuxer(dstFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerTrack = muxer.addTrack(format)
            muxer.start()

            val maxInput = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                try { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) } catch (_: Exception) { 64 * 1024 }
            } else 64 * 1024
            val bufferSize = maxOf(64 * 1024, maxInput)
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            var lastPresentationTimeUs = 0L
            var isFirstSample = true

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endMs * 1000) break

                val adjustedTimeUs = (sampleTimeUs - (startMs * 1000)).coerceAtLeast(0L)
                if (isFirstSample) {
                    lastPresentationTimeUs = 0L
                    isFirstSample = false
                } else if (adjustedTimeUs > lastPresentationTimeUs) {
                    lastPresentationTimeUs = adjustedTimeUs
                } else {
                    lastPresentationTimeUs += 1000L
                }

                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = lastPresentationTimeUs
                bufferInfo.flags = com.auraplayer.audio.MuxerSampleFlags.forMuxer(extractor.sampleFlags)

                muxer.writeSampleData(muxerTrack, buffer, bufferInfo)
                extractor.advance()
            }
        } finally {
            try {
                muxer?.stop()
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo detener el muxer al finalizar el corte", e)
            }
            try {
                muxer?.release()
            } catch (e: Exception) {
                AppLog.d(TAG, "No se pudo liberar el muxer al finalizar el corte", e)
            }
        }
    } catch (e: Exception) {
        AppLog.e(TAG, "Error recortando audio nativamente: ${e.message}", e)
        if (dstFile.exists() && dstFile.length() < 1024L) {
            dstFile.delete()
        }
        throw e
    } finally {
        try {
            extractor.release()
        } catch (_: Throwable) {}
    }
}
