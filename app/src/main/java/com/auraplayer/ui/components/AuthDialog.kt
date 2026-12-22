package com.auraplayer.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.auraplayer.data.repository.UserProfile
import com.auraplayer.data.repository.UserManager
import com.auraplayer.data.repository.verificationResendButtonLabel
import com.auraplayer.ui.deathnote.ChamferShape
import com.auraplayer.ui.deathnote.DeathNoteBodyFamily
import com.auraplayer.ui.deathnote.DeathNoteChamferButton
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.deathnote.DeathNoteHudFamily
import com.auraplayer.ui.deathnote.DeathNoteTitleFamily
import com.auraplayer.ui.deathnote.deathNoteCornerTicks
import com.auraplayer.ui.deathnote.deathNoteGlitchPress
import com.auraplayer.ui.deathnote.deathNotePanelEntrance
import com.auraplayer.ui.motion.MotionGate
import com.auraplayer.ui.motion.rememberInfiniteTransition
import com.auraplayer.ui.theme.rememberIsAppInForeground
import com.auraplayer.ui.theme.rememberReducedMotion
import com.auraplayer.util.CreatorConfig
import com.auraplayer.util.openEmailInbox
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val KiraGold = Color(0xFFD4AF37)

/** Aviso de verificación con indicaciones para encontrar el correo si cae en Spam. */
internal fun verificationEmailNotice(isRegistration: Boolean): String = if (isRegistration) {
    "Cuenta creada. Te enviamos un correo de verificación. Si no aparece en Recibidos, " +
        "búscalo en Spam o No deseado y márcalo como «No es spam» para que los próximos " +
        "lleguen a tu bandeja. Luego pulsa «Ya verifiqué mi correo»."
} else {
    "Tu correo aún no está verificado. Revisa Recibidos y, si no está, Spam o No deseado; " +
        "márcalo como «No es spam» y verifica tu cuenta para activar todas las funciones."
}

internal const val VERIFICATION_RESENT_NOTICE =
    "Correo reenviado. Revisa Recibidos y Spam o No deseado; si está en Spam, márcalo como «No es spam»."

/** Traduce errores técnicos de Firebase a mensajes claros en español. */
internal fun authErrorMessage(raw: String?): String {
    val msg = raw.orEmpty()
    return when {
        msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
            msg.contains("configuration-not-found", ignoreCase = true) ->
            "Firebase Authentication no está configurado para este proyecto. Activa el proveedor de correo/contraseña en Firebase Console."
        msg.contains("API key not valid", ignoreCase = true) ||
            msg.contains("api-key-not-valid", ignoreCase = true) ->
            "Firebase no está configurado correctamente. Verifica google-services.json."
        msg.contains("network", ignoreCase = true) ->
            "Sin conexión. Verifica tu internet e inténtalo de nuevo."
        msg.isBlank() -> "Error de autenticación"
        else -> msg
    }
}

@Composable
fun AuthDialog(
    userManager: UserManager,
    creatorOnly: Boolean = false,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val foreground = rememberIsAppInForeground()

    var isLoginTab by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var resendingVerification by remember { mutableStateOf(false) }
    var verificationNotice by remember { mutableStateOf<String?>(null) }
    var pendingCreatorWelcome by remember { mutableStateOf(false) }
    var verificationClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val creatorIdentity = CreatorConfig.isCreator(email.trim())
    val creatorProfile = userManager.currentUser?.isCreator == true
    val kiraAccent = creatorIdentity || creatorProfile || pendingCreatorWelcome
    val accent = if (kiraAccent) DeathNoteColors.BloodRed else DeathNoteColors.ColdTeal
    val accentSecondary = if (kiraAccent) KiraGold else DeathNoteColors.Bone

    // Scanlines animadas solo si MotionGate lo permite y la app está en primer plano.
    val scanLinesActive = MotionGate.isLoopActive(MotionGate.SCANLINES, reduced || !foreground)
    val scanTransition = rememberInfiniteTransition(label = "auth_scanlines")
    val scanPhase by scanTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auth_scan_phase"
    )

    fun finishSuccess(profile: UserProfile) {
        val creatorWelcome = profile.isCreator && profile.isEmailVerified && !profile.isGuest
        val welcomeText = when {
            creatorWelcome -> "BIENVENIDO, CREADOR OFICIAL // ACCESO KIRA CONCEDIDO"
            profile.isGuest -> "Modo invitado anónimo activado. Tus datos se guardan solo en este dispositivo."
            else -> "Sesión iniciada como ${profile.name}"
        }
        Toast.makeText(context, welcomeText, Toast.LENGTH_LONG).show()
        verificationNotice = null
        pendingCreatorWelcome = false
        onSuccess()
    }

    fun handleProfileResult(profile: UserProfile, isRegistration: Boolean) {
        if (creatorOnly) {
            if (!profile.isGuest && profile.isCreator && profile.isEmailVerified) {
                finishSuccess(profile)
            } else {
                // En un dispositivo bloqueado no se deja una sesión de otra cuenta.
                userManager.logout()
                pendingCreatorWelcome = false
                errorMessage = "Solo el Creador Oficial con correo verificado puede desbloquear este dispositivo."
            }
            return
        }
        if (!profile.isGuest && !profile.isEmailVerified) {
            pendingCreatorWelcome = profile.isCreator
            verificationNotice = verificationEmailNotice(isRegistration)
        } else {
            finishSuccess(profile)
        }
    }

    fun submitEmailAuth() {
        if (isLoading) return
        focusManager.clearFocus()
        errorMessage = null
        verificationNotice = null
        if (creatorOnly && !CreatorConfig.isCreator(email.trim())) {
            errorMessage = "Solo el Creador Oficial puede desbloquear este dispositivo."
            return
        }
        isLoading = true
        scope.launch {
            if (isLoginTab) {
                val res = userManager.login(email, password)
                isLoading = false
                res.onSuccess { profile -> handleProfileResult(profile, isRegistration = false) }
                    .onFailure { errorMessage = authErrorMessage(it.localizedMessage) }
            } else {
                val res = userManager.register(name, email, password, "◆")
                isLoading = false
                res.onSuccess { profile -> handleProfileResult(profile, isRegistration = true) }
                    .onFailure { errorMessage = authErrorMessage(it.localizedMessage) }
            }
        }
    }

    fun submitPasswordReset() {
        if (isLoading) return
        focusManager.clearFocus()
        errorMessage = null
        if (email.isBlank()) {
            errorMessage = "Escribe tu correo electrónico para enviarte el enlace de recuperación."
            return
        }
        if (creatorOnly && !CreatorConfig.isCreator(email.trim())) {
            errorMessage = "Escribe el correo del Creador Oficial para recuperar su contraseña."
            return
        }
        isLoading = true
        scope.launch {
            val res = userManager.resetPassword(email)
            isLoading = false
            res.onSuccess {
                Toast.makeText(context, "Te enviamos un enlace para restablecer tu contraseña.", Toast.LENGTH_LONG).show()
            }.onFailure {
                errorMessage = authErrorMessage(it.localizedMessage)
            }
        }
    }

    fun submitGuest() {
        if (isLoading) return
        focusManager.clearFocus()
        errorMessage = null
        verificationNotice = null
        isLoading = true
        scope.launch {
            val res = userManager.guestLogin()
            isLoading = false
            res.onSuccess { profile -> finishSuccess(profile) }
                .onFailure { errorMessage = authErrorMessage(it.localizedMessage) }
        }
    }

    fun confirmVerification() {
        if (isLoading) return
        isLoading = true
        scope.launch {
            val profile = userManager.refreshUser().getOrNull()
            isLoading = false
            if (profile != null) {
                val stillUnverified = !profile.isGuest && !profile.isEmailVerified
                if (!stillUnverified || !profile.isCreator) {
                    finishSuccess(profile)
                } else {
                    verificationNotice =
                        "Todavía no detectamos la verificación. Revisa tu correo (también en Spam o No deseado) o continúa sin verificar por ahora."
                }
            } else {
                verificationNotice = "No se pudo actualizar el estado. Puedes continuar sin verificar por ahora."
            }
        }
    }

    fun resendVerification() {
        if (isLoading || resendingVerification) return
        val now = System.currentTimeMillis()
        if (userManager.verificationResendRemainingMs(now) > 0L) return
        resendingVerification = true
        errorMessage = null
        scope.launch {
            val res = userManager.resendVerificationEmail()
            resendingVerification = false
            verificationClockMs = System.currentTimeMillis()
            res.onSuccess {
                verificationNotice = VERIFICATION_RESENT_NOTICE
            }.onFailure {
                errorMessage = authErrorMessage(it.localizedMessage)
            }
        }
    }

    fun launchEmailInbox() {
        if (!openEmailInbox(context)) {
            Toast.makeText(
                context,
                "Abre tu app de correo y revisa Recibidos y Spam o No deseado.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Si el usuario vuelve del correo con la cuenta ya verificada, la app lo detecta
    // automáticamente y cierra el aviso sin exigir pulsar «Ya verifiqué mi correo».
    val observedUser = userManager.currentUser
    LaunchedEffect(observedUser?.isEmailVerified, verificationNotice != null) {
        val profile = observedUser
        if (verificationNotice != null && profile != null && !profile.isGuest && profile.isEmailVerified) {
            finishSuccess(profile)
        }
    }

    LaunchedEffect(verificationNotice != null) {
        if (verificationNotice == null) return@LaunchedEffect
        while (true) {
            verificationClockMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val resendRemainingMs = if (verificationNotice != null) {
        userManager.verificationResendRemainingMs(verificationClockMs)
    } else {
        0L
    }

    Dialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .deathNotePanelEntrance()
                    .clip(ChamferShape(cut = 14.dp))
                    .background(DeathNoteColors.Void)
                    .border(1.dp, accent.copy(alpha = 0.72f), ChamferShape(cut = 14.dp))
                    .deathNoteCornerTicks(color = accentSecondary.copy(alpha = 0.75f), length = 9.dp)
                    .padding(1.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeathNoteColors.Panel.copy(alpha = 0.97f))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        // Watermark original: ojo de shinigami + silueta de cuervo (sin arte con copyright)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val cx = w * 0.5f
                            val cy = h * 0.5f
                            // Ojo de shinigami estilizado
                            val eye = Path().apply {
                                moveTo(cx - w * 0.18f, cy)
                                quadraticTo(cx, cy - h * 0.44f, cx + w * 0.18f, cy)
                                quadraticTo(cx, cy + h * 0.44f, cx - w * 0.18f, cy)
                                close()
                            }
                            drawPath(
                                eye,
                                color = accent.copy(alpha = 0.22f),
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                            drawCircle(accent.copy(alpha = 0.26f), radius = h * 0.15f, center = Offset(cx, cy))
                            drawCircle(DeathNoteColors.Void, radius = h * 0.065f, center = Offset(cx, cy))
                            // Cuervo estilizado (silueta geométrica)
                            val crow = Path().apply {
                                moveTo(cx - w * 0.06f, cy - h * 0.02f)
                                lineTo(cx - w * 0.16f, cy - h * 0.26f)
                                lineTo(cx - w * 0.35f, cy - h * 0.34f)
                                lineTo(cx - w * 0.19f, cy - h * 0.12f)
                                lineTo(cx - w * 0.20f, cy + h * 0.04f)
                                lineTo(cx - w * 0.06f, cy + h * 0.20f)
                                lineTo(cx + w * 0.04f, cy + h * 0.06f)
                                lineTo(cx + w * 0.22f, cy + h * 0.12f)
                                lineTo(cx + w * 0.36f, cy - h * 0.04f)
                                lineTo(cx + w * 0.16f, cy - h * 0.06f)
                                lineTo(cx + w * 0.08f, cy - h * 0.26f)
                                close()
                            }
                            drawPath(crow, color = DeathNoteColors.Muted.copy(alpha = 0.16f))
                            // Scanlines gated
                            if (scanLinesActive) {
                                val offset = scanPhase * 8.dp.toPx()
                                var y = -offset
                                while (y < h) {
                                    drawLine(
                                        color = accentSecondary.copy(alpha = 0.05f),
                                        start = Offset(0f, y),
                                        end = Offset(w, y),
                                        strokeWidth = 1f
                                    )
                                    y += 8.dp.toPx()
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "AUTH//IDENTITY",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.8.sp,
                                    color = accent
                                )
                                Text(
                                    text = "SYS://FIREBASE",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 9.sp,
                                    letterSpacing = 1.4.sp,
                                    color = DeathNoteColors.Muted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (kiraAccent) "KIRA // ACCESO" else "HUMANO // ACCESO",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    color = accentSecondary
                                )
                                Text(
                                    text = "BUILD 254 // REGLA 40s",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 8.sp,
                                    letterSpacing = 1.sp,
                                    color = DeathNoteColors.Muted
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                creatorOnly -> "ACCESO DEL CREADOR"
                                isLoginTab -> "INICIAR SESIÓN"
                                else -> "CREAR CUENTA"
                            },
                            fontFamily = DeathNoteTitleFamily,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = if (kiraAccent) accentSecondary else DeathNoteColors.Bone
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = when {
                                creatorOnly -> "Inicia sesión con tu cuenta verificada del Creador Oficial para desbloquear este dispositivo."
                                isLoginTab -> "Sincroniza favoritos, playlists e historial bajo tu identidad."
                                else -> "Registra tu identidad para sincronizar en la nube y desbloquear tu sello."
                            },
                            fontFamily = DeathNoteBodyFamily,
                            fontSize = 12.sp,
                            color = DeathNoteColors.Muted
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Tabs chamferadas con ticks y glitch (ocultas en acceso solo del Creador)
                        if (!creatorOnly) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AuthTab(
                                    label = "Iniciar Sesión",
                                    active = isLoginTab,
                                    accent = accent,
                                    accentSecondary = accentSecondary,
                                    enabled = !isLoading,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    isLoginTab = true
                                    errorMessage = null
                                }
                                AuthTab(
                                    label = "Crear Cuenta",
                                    active = !isLoginTab,
                                    accent = accent,
                                    accentSecondary = accentSecondary,
                                    enabled = !isLoading,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    isLoginTab = false
                                    errorMessage = null
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        AnimatedVisibility(visible = errorMessage != null, enter = fadeIn(), exit = fadeOut()) {
                            errorMessage?.let { msg ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clip(ChamferShape(cut = 6.dp))
                                        .background(DeathNoteColors.BloodRed.copy(alpha = 0.14f))
                                        .border(1.dp, DeathNoteColors.BloodRed.copy(alpha = 0.62f), ChamferShape(cut = 6.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ERR//",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeathNoteColors.BloodRed
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = msg,
                                        fontFamily = DeathNoteBodyFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = DeathNoteColors.HoloWhite,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = verificationNotice != null, enter = fadeIn(), exit = fadeOut()) {
                            verificationNotice?.let { notice ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clip(ChamferShape(cut = 8.dp))
                                        .background(accent.copy(alpha = 0.10f))
                                        .border(1.dp, accent.copy(alpha = 0.55f), ChamferShape(cut = 8.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "SYS://VERIFY-EMAIL",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.4.sp,
                                        color = accentSecondary
                                    )
                                    Text(
                                        text = notice,
                                        fontFamily = DeathNoteBodyFamily,
                                        fontSize = 12.sp,
                                        color = DeathNoteColors.Bone
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DeathNoteChamferButton(
                                            onClick = { launchEmailInbox() },
                                            enabled = !isLoading,
                                            lMode = !kiraAccent,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "ABRIR MI CORREO",
                                                fontFamily = DeathNoteHudFamily,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp,
                                                color = DeathNoteColors.Bone
                                            )
                                        }
                                        DeathNoteChamferButton(
                                            onClick = { resendVerification() },
                                            enabled = !isLoading && !resendingVerification && resendRemainingMs <= 0L,
                                            lMode = !kiraAccent,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    resendingVerification -> "ENVIANDO…"
                                                    resendRemainingMs > 0L ->
                                                        verificationResendButtonLabel(resendRemainingMs).uppercase()
                                                    else -> "REENVIAR CORREO"
                                                },
                                                fontFamily = DeathNoteHudFamily,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp,
                                                color = DeathNoteColors.Bone
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DeathNoteChamferButton(
                                            onClick = { confirmVerification() },
                                            enabled = !isLoading,
                                            active = true,
                                            lMode = !kiraAccent,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "YA VERIFIQUÉ MI CORREO",
                                                fontFamily = DeathNoteHudFamily,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp,
                                                color = DeathNoteColors.Bone
                                            )
                                        }
                                        DeathNoteChamferButton(
                                            onClick = {
                                                finishSuccess(
                                                    userManager.currentUser ?: UserProfile(
                                                        email = "",
                                                        name = "Melómano",
                                                        isGuest = true
                                                    )
                                                )
                                            },
                                            enabled = !isLoading,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "CONTINUAR POR AHORA",
                                                fontFamily = DeathNoteHudFamily,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp,
                                                color = DeathNoteColors.Muted
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!isLoginTab) {
                                AuthHudField(
                                    value = name,
                                    onValueChange = { name = it; errorMessage = null },
                                    label = "IDENTIDAD // NOMBRE O APODO",
                                    enabled = !isLoading,
                                    accent = accent,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                                )
                            }
                            AuthHudField(
                                value = email,
                                onValueChange = { email = it; errorMessage = null },
                                label = "CORREO ELECTRÓNICO",
                                enabled = !isLoading,
                                accent = accent,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                )
                            )
                            AuthHudField(
                                value = password,
                                onValueChange = { password = it; errorMessage = null },
                                label = "CONTRASEÑA",
                                enabled = !isLoading,
                                accent = accent,
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailing = {
                                    Text(
                                        text = if (passwordVisible) "OCULTAR" else "MOSTRAR",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                        color = accentSecondary,
                                        modifier = Modifier
                                            .clickable(enabled = !isLoading) { passwordVisible = !passwordVisible }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitEmailAuth() })
                            )
                        }

                        if (isLoginTab) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "¿Olvidaste tu contraseña?",
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentSecondary,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clickable(enabled = !isLoading) { submitPasswordReset() }
                                    .padding(vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Botón principal chamferado con glow/glitch
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ChamferShape(cut = 9.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        if (kiraAccent) listOf(accent, Color(0xFF7A0C10))
                                        else listOf(accent, Color(0xFF1F6F66))
                                    )
                                )
                                .border(1.dp, accentSecondary.copy(alpha = 0.55f), ChamferShape(cut = 9.dp))
                                .deathNoteCornerTicks(color = accentSecondary.copy(alpha = 0.7f), length = 6.dp)
                                .deathNoteGlitchPress(enabled = !isLoading)
                                .clickable(enabled = !isLoading) { submitEmailAuth() }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        color = DeathNoteColors.HoloWhite,
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "VERIFICANDO IDENTIDAD...",
                                        fontFamily = DeathNoteHudFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = DeathNoteColors.HoloWhite
                                    )
                                }
                            } else {
                                Text(
                                    text = if (isLoginTab) "Iniciar Sesión" else "Crear Cuenta",
                                    fontFamily = DeathNoteHudFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.1.sp,
                                    color = DeathNoteColors.HoloWhite
                                )
                            }
                        }

                        if (!creatorOnly) {
                            Spacer(modifier = Modifier.height(10.dp))

                            DeathNoteChamferButton(
                                onClick = { submitGuest() },
                                enabled = !isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                lMode = true,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Continuar como Invitado (anónimo)",
                                        fontFamily = DeathNoteBodyFamily,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeathNoteColors.Bone
                                    )
                                }
                            }

                            if (!kiraAccent) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "// La verificación de correo protege tu sincronización. Los invitados guardan todo solo en este dispositivo.",
                                    fontFamily = DeathNoteBodyFamily,
                                    fontSize = 10.5.sp,
                                    color = DeathNoteColors.Muted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (creatorOnly) "Cancelar" else "Omitir por ahora",
                                fontFamily = DeathNoteHudFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.8.sp,
                                color = DeathNoteColors.Muted,
                                modifier = Modifier
                                    .clickable(enabled = !isLoading) { onDismiss() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthTab(
    label: String,
    active: Boolean,
    accent: Color,
    accentSecondary: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = ChamferShape(cut = 7.dp)
    Box(
        modifier = modifier
            .deathNoteGlitchPress(enabled = enabled)
            .clip(shape)
            .background(if (active) accent.copy(alpha = 0.20f) else DeathNoteColors.PanelElevated)
            .border(1.dp, if (active) accent.copy(alpha = 0.85f) else DeathNoteColors.PanelBorder, shape)
            .deathNoteCornerTicks(
                color = if (active) accentSecondary.copy(alpha = 0.8f) else DeathNoteColors.Muted.copy(alpha = 0.4f),
                length = 5.dp
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = if (active) DeathNoteColors.HoloWhite else DeathNoteColors.Muted
        )
    }
}

@Composable
private fun AuthHudField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val shape = ChamferShape(cut = 6.dp)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontFamily = DeathNoteHudFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = accent.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = DeathNoteBodyFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = DeathNoteColors.HoloWhite
            ),
            cursorBrush = SolidColor(accent),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(DeathNoteColors.PanelElevated)
                        .border(1.dp, accent.copy(alpha = 0.38f), shape)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(
                                text = label.substringAfter("//").trim().lowercase()
                                    .replaceFirstChar { it.uppercase() },
                                fontFamily = DeathNoteBodyFamily,
                                fontSize = 13.sp,
                                color = DeathNoteColors.Muted.copy(alpha = 0.7f)
                            )
                        }
                        innerTextField()
                    }
                    trailing?.invoke()
                }
            }
        )
    }
}
