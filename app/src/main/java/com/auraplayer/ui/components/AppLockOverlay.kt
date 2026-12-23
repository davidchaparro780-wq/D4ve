package com.auraplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.auraplayer.util.AppLockLogic
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.util.BiometricHelper
import com.auraplayer.util.findActivity

/**
 * Pantalla de bloqueo total de la app: acepta huella/biometría o PIN numérico.
 * Se dibuja por encima de todo el contenido hasta desbloquear.
 */
@Composable
fun AppLockOverlay(
    pinHash: String,
    biometricAvailable: Boolean,
    onUnlocked: () -> Unit,
    verifyPin: ((String) -> Boolean)? = null
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var biometricRunning by remember { mutableStateOf(false) }

    fun tryBiometric() {
        val activity = context.findActivity() ?: return
        if (!biometricAvailable || biometricRunning) return
        biometricRunning = true
        error = null
        BiometricHelper.authenticate(
            activity = activity,
            title = "Desbloquear DaVE Player",
            subtitle = "Usa tu huella o biometría para entrar",
            negativeButtonText = "Usar PIN",
            onSuccess = {
                biometricRunning = false
                onUnlocked()
            },
            onError = { msg ->
                biometricRunning = false
                error = msg
            },
            onCancel = { biometricRunning = false }
        )
    }

    LaunchedEffect(Unit) {
        if (biometricAvailable) tryBiometric()
    }

    fun submitPin() {
        val valid = verifyPin?.invoke(pin) ?: AppLockLogic.verifyPin(pin, pinHash)
        if (valid) {
            error = null
            pin = ""
            onUnlocked()
        } else {
            error = "PIN incorrecto. Inténtalo de nuevo."
            pin = ""
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1000f)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF05070D), Color(0xFF0B1020), Color(0xFF05070D))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .background(DeathNoteColors.BloodRed.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                    .border(1.dp, DeathNoteColors.BloodRed.copy(alpha = 0.6f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Aplicación bloqueada",
                    tint = DeathNoteColors.BloodRed,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "DAVE PLAYER BLOQUEADO",
                fontFamily = DeathNoteHudFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = 1.2.sp,
                color = DeathNoteColors.Bone,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Desbloquea con tu huella o introduce tu PIN para continuar.",
                fontSize = 12.sp,
                color = Color(0xFFC5D2E0),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))

            OutlinedTextField(
                value = pin,
                onValueChange = { value ->
                    val digits = value.filter { it.isDigit() }.take(8)
                    pin = digits
                    error = null
                },
                label = { Text("PIN de acceso") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DeathNoteColors.BloodRed,
                    focusedLabelColor = DeathNoteColors.BloodRed,
                    cursorColor = DeathNoteColors.Bone,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            if (error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = error ?: "",
                    color = Color(0xFFF87171),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { submitPin() },
                enabled = pin.length >= 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DeathNoteColors.BloodRed,
                    disabledContainerColor = Color(0xFF2A1215)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Desbloquear con PIN", color = Color.White, fontWeight = FontWeight.Bold)
            }

            if (biometricAvailable) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { tryBiometric() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = DeathNoteColors.ColdTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.height(0.dp))
                    Text(
                        text = "  Usar huella",
                        color = DeathNoteColors.Bone,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
