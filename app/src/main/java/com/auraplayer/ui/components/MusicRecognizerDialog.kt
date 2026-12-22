package com.auraplayer.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.util.FriendlyErrors
import com.auraplayer.util.MusicRecognitionService
import com.auraplayer.util.RecognizedSong
import kotlinx.coroutines.launch

/**
 * Diálogo "¿Qué canción suena?": escucha unos segundos el micrófono y consulta
 * AudD con el token configurado por el usuario. Permite buscar el resultado en Explorar.
 */
@Composable
fun MusicRecognizerDialog(
    token: String,
    onDismiss: () -> Unit,
    onSearchOnline: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var listening by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RecognizedSong?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun startRecognition() {
        if (listening) return
        if (token.isBlank()) {
            errorText = "Configura tu token de AudD en Ajustes › Seguridad y sistema › Token de reconocimiento musical."
            return
        }
        errorText = null
        result = null
        listening = true
        scope.launch {
            val outcome = MusicRecognitionService.recognize(context, token)
            listening = false
            outcome.onSuccess { result = it }
                .onFailure { throwable ->
                    errorText = when (throwable) {
                        is IllegalStateException -> throwable.message ?: "No se reconoció la música"
                        else -> FriendlyErrors.forThrowable(throwable, "No se reconoció la música. Inténtalo de nuevo.")
                    }
                }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecognition()
        else errorText = "Sin permiso de micrófono no se puede reconocer la música."
    }

    fun requestStart() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startRecognition() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    AlertDialog(
        onDismissRequest = { if (!listening) onDismiss() },
        containerColor = Color(0xFF0D1222),
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "RECONOCER MÚSICA",
                    fontFamily = DeathNoteHudFamily,
                    fontWeight = FontWeight.Bold,
                    color = DeathNoteColors.Bone,
                    fontSize = 15.sp,
                    letterSpacing = 0.8.sp
                )
                IconButton(onClick = { if (!listening) onDismiss() }) {
                    Text("×", color = DeathNoteColors.Muted, fontWeight = FontWeight.Bold)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    listening -> {
                        CircularProgressIndicator(color = DeathNoteColors.BloodRed, modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Escuchando… acerca el micrófono a la música",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Grabando 8 segundos de audio",
                            color = Color(0xFFC5D2E0),
                            fontSize = 11.sp
                        )
                    }
                    result != null -> {
                        val song = result!!
                        if (song.coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = song.coverUrl,
                                contentDescription = "Carátula de ${song.title}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF1E293B))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = song.artist,
                            color = DeathNoteColors.ColdTeal,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        if (song.album.isNotBlank() || song.releaseDate.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = listOf(song.album, song.releaseDate).filter { it.isNotBlank() }.joinToString(" · "),
                                color = Color(0xFFC5D2E0),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                onSearchOnline(song.searchQuery())
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.BloodRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buscar en Explorar", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = { requestStart() }) {
                            Text("Reconocer otra vez", color = Color(0xFFC5D2E0))
                        }
                    }
                    else -> {
                        Text(
                            text = "Pulsa el botón y deja que DaVE escuche unos segundos para identificar la canción.",
                            color = Color(0xFFB8C4D9),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { requestStart() },
                            colors = ButtonDefaults.buttonColors(containerColor = DeathNoteColors.BloodRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Escuchar ahora", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorText ?: "",
                        color = Color(0xFFF87171),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF7F1D1D).copy(alpha = 0.25f))
                            .padding(8.dp)
                    )
                }
            }
        },
        confirmButton = {
            if (!listening) {
                TextButton(onClick = onDismiss) {
                    Text("Cerrar", color = Color(0xFFC5D2E0))
                }
            }
        }
    )
}
