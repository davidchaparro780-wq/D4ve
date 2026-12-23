package com.auraplayer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pantalla de bloqueo total para cuentas inhabilitadas por el Creador Oficial.
 * No tiene acciones para omitir, iniciar sesión como invitado ni cerrar el aviso.
 */
@Composable
fun AccountLockedScreen(
    accountEmail: String,
    checking: Boolean,
    notice: String?,
    onRetry: () -> Unit,
    onCreatorLogin: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF05070D), Color(0xFF0F1424))))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF111827))
                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Cuenta bloqueada",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Cuenta inhabilitada",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (accountEmail.isNotBlank()) {
                    "La cuenta $accountEmail fue inhabilitada por el Creador Oficial. " +
                        "El acceso a DaVE Player está bloqueado en este dispositivo hasta que vuelva a ser habilitada."
                } else {
                    "Tu cuenta fue inhabilitada por el Creador Oficial. " +
                        "El acceso a DaVE Player está bloqueado en este dispositivo hasta que vuelva a ser habilitada."
                },
                color = Color(0xFFCBD5E1),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            notice?.takeIf { it.isNotBlank() }?.let { msg ->
                Spacer(Modifier.height(14.dp))
                Text(
                    text = msg,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onRetry,
                enabled = !checking,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2563EB),
                    contentColor = Color.White,
                    disabledContainerColor = Color(0xFF1E293B),
                    disabledContentColor = Color(0xFFC5D2E0)
                )
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        color = Color(0xFFC5D2E0),
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Comprobando…", fontWeight = FontWeight.Bold)
                } else {
                    Text("Comprobar de nuevo", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCreatorLogin,
                enabled = !checking,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD4AF37))
            ) {
                Text("Acceso del Creador Oficial", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Solo el Creador Oficial puede desbloquear este dispositivo. " +
                    "Si crees que es un error, contacta con él.",
                color = Color(0xFFA9BEE3),
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Pantalla de verificación previa al acceso. Si la comprobación falla (sin conexión
 * o Firestore no disponible), permanece en modo fail-closed y ofrece reintentar en
 * lugar de dejar entrar a la interfaz principal sin confirmación del servidor.
 */
@Composable
fun AccountVerifyingScreen(
    notice: String? = null,
    checking: Boolean = true,
    onRetry: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF05070D), Color(0xFF0F1424))))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF111827))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (checking || notice.isNullOrBlank()) {
                CircularProgressIndicator(color = Color(0xFF38BDF8), strokeWidth = 3.dp)
            } else {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Verificación pendiente",
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Verificando cuenta…",
                color = Color(0xFFE2E8F0),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Comprobando el estado de acceso con el Creador Oficial",
                color = Color(0xFFA9BEE3),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            notice?.takeIf { it.isNotBlank() }?.let { msg ->
                Spacer(Modifier.height(14.dp))
                Text(
                    text = msg,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
            if (onRetry != null) {
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onRetry,
                    enabled = !checking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2563EB),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF1E293B),
                        disabledContentColor = Color(0xFFC5D2E0)
                    )
                ) {
                    if (checking) {
                        CircularProgressIndicator(
                            color = Color(0xFFC5D2E0),
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Comprobando…", fontWeight = FontWeight.Bold)
                    } else {
                        Text("Reintentar comprobación", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
