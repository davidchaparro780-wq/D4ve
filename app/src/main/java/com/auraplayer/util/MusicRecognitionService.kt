package com.auraplayer.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.auraplayer.data.repository.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * Reconocimiento de música estilo Shazam usando el micrófono y la API de AudD.
 * El token lo configura el usuario en Ajustes (no hay claves incrustadas).
 */
object MusicRecognitionService {
    private const val SAMPLE_RATE = 16000
    private const val ENDPOINT = "https://api.audd.io/"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun resolveToken(context: Context): String =
        SettingsManager.getInstance(context).auddToken.trim()

    @SuppressLint("MissingPermission")
    suspend fun recognize(
        context: Context,
        token: String = resolveToken(context),
        durationMs: Int = 8000
    ): Result<RecognizedSong> = withContext(Dispatchers.IO) {
        if (token.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configura tu token de AudD en Ajustes › Seguridad y sistema › Token de reconocimiento musical.")
            )
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext Result.failure(IllegalStateException("Concede el permiso de micrófono para reconocer la música."))
        }
        var record: AudioRecord? = null
        try {
            val pcm = recordPcm(durationMs, { record = it })
            if (pcm.size < SAMPLE_RATE / 2) {
                return@withContext Result.failure(IllegalStateException("No se pudo capturar audio del micrófono."))
            }
            val wav = MusicRecognitionLogic.buildWav(pcm, SAMPLE_RATE, 1, 16)
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("api_token", token)
                .addFormDataPart("return", "apple_music,spotify")
                .addFormDataPart("file", "audio.wav", wav.toRequestBody("audio/wav".toMediaType()))
                .build()
            val request = Request.Builder()
                .url(ENDPOINT)
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("El servicio de reconocimiento respondió ${response.code}. Revisa tu conexión o token.")
                    )
                }
                val song = MusicRecognitionLogic.parseAudDResponse(raw)
                if (song != null) {
                    Result.success(song)
                } else {
                    val detail = try {
                        JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Exception) {
                        ""
                    }
                    Result.failure(
                        IllegalStateException(
                            detail.ifBlank { "No se reconoció la canción. Acerca el micrófono a la música e inténtalo otra vez." }
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { record?.stop() }
            runCatching { record?.release() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun recordPcm(durationMs: Int, expose: (AudioRecord?) -> Unit): ByteArray {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer * 2
        )
        expose(audioRecord)
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            throw IllegalStateException("El micrófono no está disponible en este momento.")
        }
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(minBuffer)
        val totalBytes = (SAMPLE_RATE * 2L * durationMs / 1000L).toInt().coerceAtLeast(minBuffer)
        try {
            audioRecord.startRecording()
            while (out.size() < totalBytes) {
                val read = audioRecord.read(buffer, 0, minOf(buffer.size, totalBytes - out.size()))
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
        } finally {
            runCatching { audioRecord.stop() }
        }
        return out.toByteArray()
    }
}
