package com.auraplayer.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.data.repository.FavoritesManager
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.data.repository.UserManager
import com.auraplayer.data.repository.verificationResendButtonLabel
import com.auraplayer.util.openEmailInbox
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UserProfileDialog(
    userManager: UserManager,
    favoritesManager: FavoritesManager,
    playlistManager: PlaylistManager,
    totalPlaysCount: Int = 0,
    onOpenCreatorPanel: (() -> Unit)? = null,
    onSyncNow: (suspend () -> com.auraplayer.data.repository.CloudSyncResult)? = null,
    onDeleteAccount: (suspend (String) -> Result<Unit>)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = userManager.currentUser ?: return
    var authActionMessage by remember { mutableStateOf<String?>(null) }
    var authActionLoading by remember { mutableStateOf(false) }
    var verificationClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var syncLoading by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteLoading by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    val resendRemainingMs = if (!user.isGuest && !user.isEmailVerified) {
        userManager.verificationResendRemainingMs(verificationClockMs)
    } else {
        0L
    }

    LaunchedEffect(user.isEmailVerified, user.isGuest) {
        if (user.isGuest || user.isEmailVerified) return@LaunchedEffect
        while (true) {
            verificationClockMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    // Si la verificación se completa mientras el perfil está abierto, se avisa al instante.
    var wasEmailVerified by remember { mutableStateOf(user.isEmailVerified) }
    LaunchedEffect(user.isEmailVerified) {
        if (!user.isGuest && user.isEmailVerified && !wasEmailVerified) {
            authActionMessage = "Correo verificado correctamente."
        }
        wasEmailVerified = user.isEmailVerified
    }

    val favoriteIds = remember { favoritesManager.getFavoriteIds() }
    val playlists = remember { playlistManager.getPlaylists() }

    val lastSyncFormatted = remember(user.lastSyncTime) {
        if (user.lastSyncTime > 0) {
            SimpleDateFormat("d MMM, HH:mm", Locale("es", "ES")).format(Date(user.lastSyncTime))
        } else "Nunca respaldado"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0C101D),
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Glowing Avatar Circle
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF8B5CF6), Color(0xFFEC4899), Color(0xFF38BDF8))
                            )
                        )
                        .border(2.dp, Color(0xFFFFD700), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(user.avatarEmoji, fontSize = 38.sp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (user.isCreator) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = "Sello del Creador",
                            tint = Color(0xFFFFD700),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = if (user.isCreator) "Creador Oficial" else user.name,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        fontSize = 20.sp,
                        textAlign = TextAlign.Center
                    )
                }

                if (user.isCreator) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFD700).copy(alpha = 0.18f),
                        border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = Brush.horizontalGradient(listOf(Color(0xFFFFD700), Color(0xFFF59E0B))))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Creador Oficial", color = Color(0xFFFFD700), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(
                    text = if (user.isGuest) "Invitado anónimo" else user.email,
                    fontSize = 12.sp,
                    color = Color(0xFFC5D2E0),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                // VIP Member Badge
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFD700).copy(alpha = 0.15f),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = Brush.horizontalGradient(listOf(Color(0xFFFFD700), Color(0xFFF59E0B))))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Headphones, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = user.memberTier,
                            color = Color(0xFFFFD700),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Stats Counter Row (Favoritos, Playlists, Plays)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatCard(
                        title = "Favoritos",
                        value = "${favoriteIds.size}",
                        icon = Icons.Default.Favorite,
                        iconColor = Color(0xFFEC4899),
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = "Playlists",
                        value = "${playlists.size}",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        iconColor = Color(0xFF38BDF8),
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = "Escuchas",
                        value = "$totalPlaysCount",
                        icon = Icons.Default.Headphones,
                        iconColor = Color(0xFF10B981),
                        modifier = Modifier.weight(1f)
                    )
                }

                // 1.5 Creator panel (only visible to the verified creator)
                if (user.isCreator && onOpenCreatorPanel != null) {
                    Button(
                        onClick = {
                            onOpenCreatorPanel()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB31217), contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Panel del Creador", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                // Email verification status (non-guest accounts)
                if (!user.isGuest) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF151C33))
                            .border(
                                1.dp,
                                if (user.isEmailVerified) Color(0xFF10B981).copy(alpha = 0.4f) else Color(0xFFF59E0B).copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (user.isEmailVerified) Icons.Default.Verified else Icons.Default.Info,
                                    contentDescription = null,
                                    tint = if (user.isEmailVerified) Color(0xFF10B981) else Color(0xFFF59E0B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (user.isEmailVerified) "Correo verificado" else "Correo pendiente de verificación",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                            if (!user.isEmailVerified) {
                                Text(
                                    text = "Verifica tu correo desde el enlace enviado. Si no lo ves en Recibidos, búscalo en Spam o No deseado y márcalo como «No es spam».",
                                    fontSize = 10.sp,
                                    color = Color(0xFFC5D2E0)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            if (authActionLoading || resendRemainingMs > 0L) return@OutlinedButton
                                            authActionLoading = true
                                            scope.launch {
                                                val res = userManager.resendVerificationEmail()
                                                authActionLoading = false
                                                verificationClockMs = System.currentTimeMillis()
                                                authActionMessage = res.fold(
                                                    onSuccess = { "Correo reenviado. Revisa Recibidos y Spam o No deseado; si está en Spam, márcalo como «No es spam»." },
                                                    onFailure = { it.localizedMessage ?: "No se pudo reenviar el correo" }
                                                )
                                            }
                                        },
                                        enabled = !authActionLoading && resendRemainingMs <= 0L,
                                        modifier = Modifier.height(34.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = if (resendRemainingMs > 0L) {
                                                verificationResendButtonLabel(resendRemainingMs)
                                            } else {
                                                "Reenviar correo"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (!openEmailInbox(context)) {
                                                Toast.makeText(
                                                    context,
                                                    "Abre tu app de correo y revisa Recibidos y Spam o No deseado.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        },
                                        enabled = !authActionLoading,
                                        modifier = Modifier.height(34.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text("Abrir correo", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (authActionLoading) return@Button
                                        authActionLoading = true
                                        scope.launch {
                                            val res = userManager.refreshUser()
                                            authActionLoading = false
                                            authActionMessage = res.fold(
                                                onSuccess = {
                                                    if (it.isEmailVerified) "Correo verificado correctamente." else "Aún no detectamos la verificación. Revisa tu correo (también en Spam o No deseado)."
                                                },
                                                onFailure = { it.localizedMessage ?: "No se pudo actualizar el estado" }
                                            )
                                        }
                                    },
                                    enabled = !authActionLoading,
                                    modifier = Modifier.height(34.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                                ) {
                                    Text("Ya verifiqué", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            authActionMessage?.let { msg ->
                                Text(msg, fontSize = 10.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // 2. Cloud Sync Card (sincronización real con Firestore; invitado = solo local)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF151C33))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sincronización en la nube", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (user.isGuest) {
                                "Como invitado, tus favoritos, listas y ajustes se guardan solo en este dispositivo. Inicia sesión para sincronizarlos entre dispositivos."
                            } else {
                                "Tus favoritos, listas, historial y ajustes se sincronizan con tu cuenta en Firestore y se fusionan por campo sin perder cambios."
                            },
                            fontSize = 11.sp,
                            color = Color(0xFFC5D2E0)
                        )
                        Text(
                            text = if (user.isGuest) {
                                "Almacenamiento: solo local"
                            } else {
                                "Última sincronización: $lastSyncFormatted"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                        )

                        if (!user.isGuest) {
                            Button(
                                onClick = {
                                    if (syncLoading) return@Button
                                    val action = onSyncNow
                                    if (action == null) {
                                        Toast.makeText(context, "Sincronización no disponible en este momento", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    syncLoading = true
                                    syncMessage = null
                                    scope.launch {
                                        val result = runCatching { action() }.getOrNull()
                                        syncLoading = false
                                        val (toast, inline) = when (result) {
                                            is com.auraplayer.data.repository.CloudSyncResult.Synced ->
                                                "☁️ Sincronizado con la nube" to
                                                    if (result.pushed) "Sincronización completada." else "Todo está al día."
                                            is com.auraplayer.data.repository.CloudSyncResult.OfflineFallback ->
                                                "Sin conexión: datos guardados localmente" to
                                                    "No se pudo contactar la nube. Se reintentará automáticamente."
                                            is com.auraplayer.data.repository.CloudSyncResult.GuestLocalOnly ->
                                                "Los datos de invitado son solo locales" to "Inicia sesión para sincronizar."
                                            null -> "No se pudo sincronizar" to "Intenta de nuevo en un momento."
                                        }
                                        syncMessage = inline
                                        Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = !syncLoading,
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
                            ) {
                                if (syncLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (syncLoading) "Sincronizando…" else "Sincronizar ahora",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                            syncMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    fontSize = 10.sp,
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Member info text
                Text(
                    text = "Miembro activo desde: ${user.memberSince}",
                    fontSize = 11.sp,
                    color = Color(0xFFA9BEE3),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                // 3. Eliminar cuenta (obligatorio para Google Play y privacidad)
                if (user.isCreator) {
                    Text(
                        text = "La cuenta del Creador Oficial está protegida y no puede eliminarse desde la app.",
                        fontSize = 10.sp,
                        color = Color(0xFFA9BEE3),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF151C33))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Eliminar cuenta",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = "Borra tu perfil, tus datos sincronizados en la nube y tu cuenta de Firebase. Esta acción es permanente.",
                                fontSize = 10.sp,
                                color = Color(0xFFC5D2E0)
                            )
                            OutlinedButton(
                                onClick = {
                                    deletePassword = ""
                                    deleteError = null
                                    showDeleteDialog = true
                                },
                                enabled = !authActionLoading && !syncLoading,
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                                border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(
                                    brush = Brush.horizontalGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C)))
                                )
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (user.isGuest) "Eliminar cuenta de invitado" else "Eliminar mi cuenta",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        userManager.logout()
                        Toast.makeText(context, "Sesión cerrada correctamente", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cerrar Sesión", color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Cerrar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    )

    if (showDeleteDialog) {
        val canConfirmDelete = !deleteLoading && (user.isGuest || deletePassword.isNotBlank())
        AlertDialog(
            onDismissRequest = {
                if (!deleteLoading) {
                    showDeleteDialog = false
                    deletePassword = ""
                    deleteError = null
                }
            },
            containerColor = Color(0xFF0C101D),
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Eliminar cuenta",
                    color = Color(0xFFEF4444),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Esta acción es permanente y no se puede deshacer. Se borrarán tu perfil, favoritos, playlists, historial y ajustes guardados en la nube, y tu cuenta de Firebase Authentication.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                    if (user.isGuest) {
                        Text(
                            text = "Como invitado, también se borrarán tus favoritos, listas y ajustes guardados en este dispositivo.",
                            color = Color(0xFFC5D2E0),
                            fontSize = 11.sp
                        )
                    } else {
                        OutlinedTextField(
                            value = deletePassword,
                            onValueChange = { deletePassword = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            enabled = !deleteLoading,
                            label = { Text("Contraseña actual", fontSize = 11.sp) },
                            supportingText = {
                                Text(
                                    "Confirma tu contraseña para eliminar la cuenta.",
                                    fontSize = 9.sp
                                )
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFFEF4444).copy(alpha = 0.75f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                                cursorColor = Color(0xFFEF4444),
                                focusedLabelColor = Color(0xFFFCA5A5),
                                unfocusedLabelColor = Color(0xFFC5D2E0)
                            )
                        )
                    }
                    deleteError?.let { message ->
                        Text(
                            text = message,
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!canConfirmDelete) return@Button
                        deleteLoading = true
                        deleteError = null
                        scope.launch {
                            val action: suspend (String) -> Result<Unit> = onDeleteAccount
                                ?: { pwd -> userManager.deleteAccount(pwd) }
                            val result = action(deletePassword)
                            deleteLoading = false
                            result.onSuccess {
                                showDeleteDialog = false
                                deletePassword = ""
                                Toast.makeText(
                                    context,
                                    "Cuenta eliminada correctamente",
                                    Toast.LENGTH_LONG
                                ).show()
                                onDismiss()
                            }.onFailure { error ->
                                deleteError = error.localizedMessage
                                    ?: "No se pudo eliminar la cuenta. Inténtalo de nuevo."
                            }
                        }
                    },
                    enabled = canConfirmDelete,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    )
                ) {
                    if (deleteLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (deleteLoading) "Eliminando…" else "Eliminar definitivamente",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        deletePassword = ""
                        deleteError = null
                    },
                    enabled = !deleteLoading
                ) {
                    Text("Cancelar", color = Color(0xFFC5D2E0))
                }
            }
        )
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF151C33))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(title, fontSize = 9.sp, color = Color(0xFFC5D2E0), fontWeight = FontWeight.Bold)
        }
    }
}
