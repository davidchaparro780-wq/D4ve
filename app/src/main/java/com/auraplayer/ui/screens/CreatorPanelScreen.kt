package com.auraplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.BuildConfig
import com.auraplayer.data.repository.ACCOUNT_PAGE_SIZE
import com.auraplayer.data.repository.AccountDirectoryRepository
import com.auraplayer.data.repository.AccountKindFilter
import com.auraplayer.data.repository.AccountListEvent
import com.auraplayer.data.repository.AccountSortOrder
import com.auraplayer.data.repository.AccountStatusFilter
import com.auraplayer.data.repository.AccountSummary
import com.auraplayer.data.repository.CreatorAuditAction
import com.auraplayer.data.repository.CreatorAuditEntry
import com.auraplayer.data.repository.GlobalConfig
import com.auraplayer.data.repository.GlobalConfigLogic
import com.auraplayer.data.repository.GlobalConfigRepository
import com.auraplayer.data.repository.GlobalConfigStore
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.auditTargetLabel
import com.auraplayer.data.repository.deviceInfoLabel
import com.auraplayer.data.repository.filterAndSortAccounts
import com.auraplayer.data.repository.isAccountOnline
import com.auraplayer.data.repository.presenceLabel
import com.auraplayer.data.repository.UserManager
import com.auraplayer.util.CreatorConfig
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun formatRemaining(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = (ms + 999L) / 1000L
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
}

private fun sourceDisplayName(source: String): String = when (source) {
    "Archive" -> "Internet Archive"
    "Deezer" -> "Deezer (preview)"
    else -> source
}

@Composable
fun CreatorPanelScreen(
    userManager: UserManager,
    accountDirectory: AccountDirectoryRepository,
    onDismiss: () -> Unit,
    onToggleSource: ((String, Boolean) -> Unit)? = null,
    onClearYouTubeCooldown: (() -> Unit)? = null,
    onClearAllCooldowns: (() -> Unit)? = null,
    onCooldownTick: (() -> Unit)? = null
) {
    val user = userManager.currentUser
    // Defensa en profundidad: el panel jamás se muestra a una cuenta no creadora.
    if (user?.isCreator != true) return
    // Los interruptores remotos exigen además correo verificado y correo canónico.
    if (!user.isEmailVerified || !CreatorConfig.isCreator(user.email)) return

    val context = androidx.compose.ui.platform.LocalContext.current
    val globalConfigRepository = remember { GlobalConfigRepository(context) }
    var remoteDraft by remember { mutableStateOf(GlobalConfigStore.current()) }
    var remoteConfigStatus by remember { mutableStateOf<String?>(null) }
    var syncingRemoteConfig by remember { mutableStateOf(false) }
    var publishingRemoteConfig by remember { mutableStateOf(false) }
    var newNotebookRule by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        syncingRemoteConfig = true
        globalConfigRepository.refresh().onSuccess { fetched ->
            remoteDraft = fetched
            remoteConfigStatus = null
        }.onFailure {
            remoteConfigStatus = "Sin conexión: mostrando la última configuración guardada."
        }
        syncingRemoteConfig = false
    }

    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf<List<AccountSummary>>(emptyList()) }
    var accountsLoading by remember { mutableStateOf(true) }
    var accountsError by remember { mutableStateOf<String?>(null) }
    var accountsRefreshKey by remember { mutableIntStateOf(0) }
    var accountsFromCache by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(AccountStatusFilter.ALL) }
    var kindFilter by remember { mutableStateOf(AccountKindFilter.ALL) }
    var sortOrder by remember { mutableStateOf(AccountSortOrder.RECENT) }
    var searchResults by remember { mutableStateOf<Pair<String, List<AccountSummary>>?>(null) }
    var searchLoading by remember { mutableStateOf(false) }
    var togglingUid by remember { mutableStateOf<String?>(null) }
    var pendingDisable by remember { mutableStateOf<AccountSummary?>(null) }
    var disableReason by remember { mutableStateOf("") }
    var accountActionError by remember { mutableStateOf<String?>(null) }
    var hasMoreAccounts by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadedExtraPages by remember { mutableStateOf(false) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var auditEntries by remember { mutableStateOf<List<CreatorAuditEntry>>(emptyList()) }
    var auditLoading by remember { mutableStateOf(true) }
    var auditError by remember { mutableStateOf<String?>(null) }
    var auditRefreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(auditRefreshKey) {
        auditLoading = true
        auditError = null
        accountDirectory.listAudit(50)
            .onSuccess { entries ->
                auditEntries = entries
                auditError = null
            }
            .onFailure { error ->
                auditError = error.localizedMessage ?: "No se pudo cargar la auditoría"
            }
        auditLoading = false
    }

    LaunchedEffect(accountsRefreshKey) {
        accountsLoading = true
        accountsError = null
        try {
            accountDirectory.observeAccounts().collect { event ->
                when (event) {
                    is AccountListEvent.Success -> {
                        if (loadedExtraPages) {
                            val firstPageIds = event.accounts.map { it.uid }.toSet()
                            val extras = accounts.filter { it.uid !in firstPageIds }
                            accounts = filterAndSortAccounts(event.accounts + extras)
                        } else {
                            accounts = event.accounts
                            hasMoreAccounts = event.rawCount >= ACCOUNT_PAGE_SIZE
                            nextCursor = event.nextCursor
                        }
                        accountsFromCache = event.fromCache
                        accountsError = null
                        accountsLoading = false
                    }
                    is AccountListEvent.Error -> {
                        accountsError = event.error.localizedMessage
                            ?: "No se pudieron cargar los usuarios"
                        accountsLoading = false
                    }
                }
            }
        } finally {
            accountsLoading = false
        }
    }

    fun updateAccountDisabled(target: AccountSummary, disable: Boolean, reason: String = "") {
        if (togglingUid != null) return
        togglingUid = target.uid
        accountActionError = null
        scope.launch {
            val result = accountDirectory.setDisabled(target.uid, disable, user.uid, reason)
            togglingUid = null
            result.onSuccess {
                accounts = accounts.map {
                    if (it.uid == target.uid) {
                        it.copy(
                            disabled = disable,
                            disabledReason = if (disable) reason.trim() else ""
                        )
                    } else {
                        it
                    }
                }
                accountsError = null
                accountActionError = null
                auditRefreshKey++
            }.onFailure { error ->
                val message = error.localizedMessage ?: "No se pudo actualizar el usuario"
                accountsError = message
                accountActionError = message
            }
        }
    }

    fun loadMoreAccounts() {
        if (loadingMore || !hasMoreAccounts) return
        loadingMore = true
        accountsError = null
        scope.launch {
            accountDirectory.loadAccountsPage(
                afterDocumentId = nextCursor,
                limit = ACCOUNT_PAGE_SIZE
            ).onSuccess { page ->
                val known = accounts.map { it.uid }.toSet()
                accounts = filterAndSortAccounts(
                    accounts + page.accounts.filter { it.uid !in known }
                )
                nextCursor = page.nextCursor
                hasMoreAccounts = page.hasMore
                loadedExtraPages = true
            }.onFailure {
                accountsError = it.localizedMessage ?: "No se pudieron cargar más usuarios"
            }
            loadingMore = false
        }
    }

    val revision by SourceChainConfig.revision.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            onCooldownTick?.invoke()
            delay(1000L)
        }
    }

    val youtubeRemaining = SourceChainConfig.youtubeCooldownRemainingMs(nowMs)
    val youtubeReason = SourceChainConfig.youtubeCooldownReason(nowMs)
    val searchRemaining = SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_SEARCH_KEY, nowMs)
    val playerRemaining = SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_PLAYER_KEY, nowMs)
    val snapshot = SourceChainConfig.snapshotCooldowns(nowMs)
    val otherCooldowns = snapshot.filterKeys { it != "YouTube" && it != SourceChainConfig.YOUTUBE_SEARCH_KEY && it != SourceChainConfig.YOUTUBE_PLAYER_KEY }
    val activeSources = SourceChainConfig.enabledSources()
    val filteredAccounts = remember(accounts, searchQuery, statusFilter, sortOrder, kindFilter) {
        filterAndSortAccounts(accounts, searchQuery, statusFilter, sortOrder, kindFilter)
    }
    val searchKey = listOf(
        searchQuery.trim(),
        kindFilter.name,
        statusFilter.name,
        sortOrder.name,
        accountsRefreshKey.toString()
    ).joinToString("|")
    val serverSearchActive = searchQuery.isNotBlank()
    val visibleAccounts = if (serverSearchActive) {
        searchResults?.takeIf { it.first == searchKey }?.second ?: filteredAccounts
    } else {
        filteredAccounts
    }
    val serverSearchSettled = searchResults?.first == searchKey

    // Búsqueda en servidor (Firestore): al escribir consulta el directorio completo,
    // incluidas las cuentas que aún no se habían cargado con «Cargar más usuarios».
    LaunchedEffect(searchKey, accountsRefreshKey) {
        if (searchQuery.isBlank()) {
            searchResults = null
            searchLoading = false
            return@LaunchedEffect
        }
        delay(350L)
        searchLoading = true
        accountDirectory.searchAccounts(
            query = searchQuery.trim(),
            kind = kindFilter,
            status = statusFilter,
            sort = sortOrder
        ).onSuccess { found ->
            searchResults = searchKey to found
            accountsError = null
        }.onFailure { error ->
            accountsError = error.localizedMessage ?: "No se pudo buscar usuarios en el servidor"
        }
        searchLoading = false
    }

    // Leer revision mantiene la UI sincronizada con setEnabled, cooldowns y última fuente usada.
    revision.let { }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF070707)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color(0xFFE8E0CF))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Panel del Creador",
                        color = Color(0xFFE8E0CF),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Control de fuentes, usuarios, cooldowns y diagnóstico",
                        color = Color(0xFFC5D2E0),
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFFFD700).copy(alpha = 0.18f))
                        .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.5f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Creador Oficial", color = Color(0xFFFFD700), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Diagnóstico
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Diagnóstico", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                DebugRow("Versión", "${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})")
                DebugRow(
                    "Proyecto Firebase",
                    runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull() ?: "No inicializado"
                )
                DebugRow("Última fuente usada", SourceChainConfig.lastSourceUsed)
                DebugRow("Fuentes activas", activeSources.joinToString(", ") { sourceDisplayName(it) }.ifBlank { "Ninguna" })
                DebugRow(
                    "YouTube en pausa",
                    if (youtubeRemaining > 0L) "Sí · ${formatRemaining(youtubeRemaining)} restantes" else "No"
                )
            }

            // Cooldowns
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Cooldowns", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                DebugRow(
                    "YouTube búsqueda",
                    if (searchRemaining > 0L) "${formatRemaining(searchRemaining)} · ${SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_SEARCH_KEY) ?: "Limitado"}" else "Sin cooldown"
                )
                DebugRow(
                    "YouTube reproducción",
                    if (playerRemaining > 0L) "${formatRemaining(playerRemaining)} · ${SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_PLAYER_KEY) ?: "Limitado"}" else "Sin cooldown"
                )
                if (otherCooldowns.isNotEmpty()) {
                    otherCooldowns.forEach { (source, pair) ->
                        DebugRow(sourceDisplayName(source), "${formatRemaining(pair.first * 1000L)} · ${pair.second}")
                    }
                } else {
                    DebugRow("Otras fuentes", "Sin cooldowns activos")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (onClearYouTubeCooldown != null) onClearYouTubeCooldown()
                            else SourceChainConfig.clearYouTubeCooldowns()
                            nowMs = System.currentTimeMillis()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB31217), contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Limpiar YouTube", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (onClearAllCooldowns != null) onClearAllCooldowns()
                            else SourceChainConfig.clearAllCooldowns()
                            nowMs = System.currentTimeMillis()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Limpiar todos", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Usuarios registrados (directorio Firestore)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Usuarios", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Cuentas registradas, en vivo. Inhabilitar bloquea el acceso a la app en su dispositivo y la sincronización.",
                            color = Color(0xFFC5D2E0),
                            fontSize = 12.sp
                        )
                    }
                    if (accountsLoading) {
                        CircularProgressIndicator(
                            color = Color(0xFF38BDF8),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = {
                            accounts = emptyList()
                            loadedExtraPages = false
                            hasMoreAccounts = false
                            nextCursor = null
                            accountsRefreshKey++
                        },
                        enabled = !accountsLoading
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Recargar usuarios",
                            tint = Color(0xFFC5D2E0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (accounts.isNotEmpty()) {
                    val loadedTotal = accounts.size
                    val loadedActive = accounts.count { !it.disabled }
                    val loadedOnline = accounts.count { isAccountOnline(it.lastSeenAt, nowMs) }
                    val loadedGuests = accounts.count { it.isGuest }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccountStatTile("Cargados", loadedTotal, Color(0xFFE8E0CF), Modifier.weight(1f))
                        AccountStatTile("Activas", loadedActive, Color(0xFF22C55E), Modifier.weight(1f))
                        AccountStatTile("En línea", loadedOnline, Color(0xFF38BDF8), Modifier.weight(1f))
                        AccountStatTile("Anónimos", loadedGuests, Color(0xFFA78BFA), Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text(
                                "Buscar en el servidor: nombre, correo, UID o teléfono",
                                color = Color(0xFFA9BEE3),
                                fontSize = 12.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = Color(0xFFC5D2E0),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Limpiar búsqueda",
                                        tint = Color(0xFFC5D2E0),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF38BDF8).copy(alpha = 0.7f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                            cursorColor = Color(0xFF38BDF8),
                            focusedContainerColor = Color(0xFF0B1220),
                            unfocusedContainerColor = Color(0xFF0B1220)
                        )
                    )

                    Text(
                        text = "Filtrar por estado",
                        color = Color(0xFFA9BEE3),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SelectorChip(
                            label = "Todas",
                            selected = statusFilter == AccountStatusFilter.ALL,
                            onClick = { statusFilter = AccountStatusFilter.ALL }
                        )
                        SelectorChip(
                            label = "Activas (${accounts.count { !it.disabled }})",
                            selected = statusFilter == AccountStatusFilter.ACTIVE,
                            onClick = { statusFilter = AccountStatusFilter.ACTIVE }
                        )
                        SelectorChip(
                            label = "Inhabilitadas (${accounts.count { it.disabled }})",
                            selected = statusFilter == AccountStatusFilter.DISABLED,
                            onClick = { statusFilter = AccountStatusFilter.DISABLED }
                        )
                    }

                    Text(
                        text = "Filtrar por tipo",
                        color = Color(0xFFA9BEE3),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SelectorChip(
                            label = "Todos (${accounts.size})",
                            selected = kindFilter == AccountKindFilter.ALL,
                            onClick = { kindFilter = AccountKindFilter.ALL }
                        )
                        SelectorChip(
                            label = "Anónimos (${accounts.count { it.isGuest }})",
                            selected = kindFilter == AccountKindFilter.GUESTS,
                            onClick = { kindFilter = AccountKindFilter.GUESTS }
                        )
                        SelectorChip(
                            label = "Registrados (${accounts.count { !it.isGuest }})",
                            selected = kindFilter == AccountKindFilter.REGISTERED,
                            onClick = { kindFilter = AccountKindFilter.REGISTERED }
                        )
                    }

                    Text(
                        text = "Ordenar",
                        color = Color(0xFFA9BEE3),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SelectorChip(
                            label = "Recientes",
                            selected = sortOrder == AccountSortOrder.RECENT,
                            onClick = { sortOrder = AccountSortOrder.RECENT }
                        )
                        SelectorChip(
                            label = "Nombre",
                            selected = sortOrder == AccountSortOrder.NAME,
                            onClick = { sortOrder = AccountSortOrder.NAME }
                        )
                        SelectorChip(
                            label = "Correo",
                            selected = sortOrder == AccountSortOrder.EMAIL,
                            onClick = { sortOrder = AccountSortOrder.EMAIL }
                        )
                    }
                }

                when {
                    accountsError != null && accounts.isEmpty() -> {
                        Text(
                            text = accountsError.orEmpty(),
                            color = Color(0xFFF59E0B),
                            fontSize = 12.sp
                        )
                        OutlinedButton(
                            onClick = { accountsRefreshKey++ },
                            enabled = !accountsLoading,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Reintentar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    accounts.isEmpty() && !accountsLoading -> {
                        Text(
                            text = "Aún no hay usuarios registrados. Las cuentas aparecen al iniciar sesión en la app.",
                            color = Color(0xFFA9BEE3),
                            fontSize = 12.sp
                        )
                    }
                    accounts.isNotEmpty() -> {
                        accountsError?.let { err ->
                            Text(text = err, color = Color(0xFFF59E0B), fontSize = 12.sp)
                        }
                        if (accountsFromCache) {
                            Text(
                                text = "Mostrando datos guardados; actualizando en vivo…",
                                color = Color(0xFFF59E0B),
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = when {
                                serverSearchActive && searchLoading -> "Buscando en el servidor…"
                                serverSearchActive && serverSearchSettled ->
                                    "${visibleAccounts.size} coincidencias en el servidor"
                                serverSearchActive ->
                                    "${visibleAccounts.size} de ${accounts.size} (buscando en el servidor…)"
                                else -> {
                                    val label = if (accounts.size == 1) "cuenta registrada" else "cuentas registradas"
                                    "${accounts.size} $label · en vivo"
                                }
                            },
                            color = Color(0xFFA9BEE3),
                            fontSize = 12.sp
                        )
                        if (visibleAccounts.isEmpty()) {
                            Text(
                                text = "No hay usuarios que coincidan con la búsqueda o el filtro.",
                                color = Color(0xFFA9BEE3),
                                fontSize = 12.sp
                            )
                        }
                        visibleAccounts.forEach { account ->
                            val isSelf = account.uid == user.uid
                            val isProtected = isSelf || account.email.equals(CreatorConfig.CREATOR_EMAIL, ignoreCase = true)
                            val online = isAccountOnline(account.lastSeenAt, nowMs)
                            val phoneLabel = deviceInfoLabel(account.deviceBrand, account.deviceModel)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (account.disabled) Color(0xFF3F1D1D)
                                            else Color(0xFF1E293B)
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                account.disabled -> Color(0xFFEF4444).copy(alpha = 0.6f)
                                                online -> Color(0xFF22C55E).copy(alpha = 0.65f)
                                                else -> Color(0xFF38BDF8).copy(alpha = 0.35f)
                                            },
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = account.displayName.firstOrNull()?.uppercase() ?: "?",
                                        color = if (account.disabled) Color(0xFFFCA5A5) else Color(0xFFE8E0CF),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = account.displayName.ifBlank { "Usuario" },
                                            color = Color(0xFFE8E0CF),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        if (isSelf) {
                                            Text(
                                                "TÚ",
                                                color = Color(0xFFFFD700),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (account.isGuest) {
                                            Text(
                                                "ANÓNIMO",
                                                color = Color(0xFF38BDF8),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else if (!account.emailVerified && !isSelf) {
                                            Text(
                                                "SIN VERIFICAR",
                                                color = Color(0xFFF59E0B),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (account.isGuest) {
                                            "Invitado anónimo · ID ${account.uid.take(8)}"
                                        } else {
                                            account.email.ifBlank { account.uid.take(12) }
                                        },
                                        color = Color(0xFFC5D2E0),
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (phoneLabel.isNotBlank()) {
                                            "$phoneLabel"
                                        } else {
                                            "Teléfono no registrado"
                                        },
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = buildString {
                                            append(presenceLabel(account.lastSeenAt, nowMs))
                                            if (account.disabled) append(" · INHABILITADO")
                                        },
                                        color = when {
                                            account.disabled -> Color(0xFFEF4444)
                                            online -> Color(0xFF22C55E)
                                            else -> Color(0xFFA9BEE3)
                                        },
                                        fontSize = 12.sp
                                    )
                                    if (account.disabled && account.disabledReason.isNotBlank()) {
                                        Text(
                                            text = "Motivo: ${account.disabledReason}",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            maxLines = 2
                                        )
                                    }
                                }
                                if (togglingUid == account.uid) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF38BDF8),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Switch(
                                        checked = !account.disabled,
                                        enabled = !isProtected && togglingUid == null,
                                        onCheckedChange = { active ->
                                            if (account.disabled) {
                                                updateAccountDisabled(account, false)
                                            } else if (!active) {
                                                disableReason = ""
                                                pendingDisable = account
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color(0xFFE8E0CF),
                                            checkedTrackColor = Color(0xFF16A34A),
                                            uncheckedThumbColor = Color(0xFFFCA5A5),
                                            uncheckedTrackColor = Color(0xFF7F1D1D)
                                        )
                                    )
                                }
                            }
                        }
                        if (searchQuery.isBlank() && (hasMoreAccounts || loadingMore)) {
                            OutlinedButton(
                                onClick = { loadMoreAccounts() },
                                enabled = !loadingMore,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (loadingMore) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF38BDF8),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cargando más usuarios…", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Text("Cargar más usuarios", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Auditoría del Creador: inhabilitaciones y habilitaciones recientes.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auditoría del Creador", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Inhabilitaciones y habilitaciones recientes (quién, a quién, cuándo y motivo).",
                            color = Color(0xFFC5D2E0),
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = { auditRefreshKey++ },
                        enabled = !auditLoading
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualizar auditoría",
                            tint = Color(0xFF38BDF8)
                        )
                    }
                }
                if (auditLoading && auditEntries.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Color(0xFF38BDF8),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cargando auditoría…", color = Color(0xFFC5D2E0), fontSize = 12.sp)
                    }
                }
                auditError?.let { message ->
                    Text(
                        text = message,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp
                    )
                }
                if (!auditLoading && auditError == null && auditEntries.isEmpty()) {
                    Text(
                        "Aún no hay acciones registradas.",
                        color = Color(0xFFA9BEE3),
                        fontSize = 12.sp
                    )
                }
                auditEntries.forEach { entry ->
                    AuditEntryRow(entry)
                }
            }

            // Fuentes activas
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Fuentes activas", color = Color(0xFFE8E0CF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Desactiva una fuente para excluirla de la cadena de búsqueda y respaldo.",
                    color = Color(0xFFC5D2E0),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                SourceChainConfig.ORDERED_SOURCES.forEach { source ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sourceDisplayName(source), color = Color(0xFFE8E0CF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            val remaining = SourceChainConfig.cooldownRemainingMs(source, nowMs)
                            if (remaining > 0L) {
                                Text(
                                    "Cooldown: ${formatRemaining(remaining)}",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Switch(
                            checked = SourceChainConfig.isEnabled(source),
                            onCheckedChange = { enabled ->
                                if (onToggleSource != null) onToggleSource(source, enabled)
                                else SourceChainConfig.setEnabled(source, enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFE8E0CF),
                                checkedTrackColor = Color(0xFFB31217)
                            )
                        )
                    }
                }
            }

            // Interruptores Remotos (Solo Creador)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF111111))
                    .border(1.dp, Color(0xFFB31217).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Interruptores Remotos (Solo Creador)",
                            color = Color(0xFFE8E0CF),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            "Se publican en Firestore app_config/global y se aplican a todos los usuarios.",
                            color = Color(0xFFC5D2E0),
                            fontSize = 12.sp
                        )
                    }
                    if (syncingRemoteConfig) {
                        CircularProgressIndicator(
                            color = Color(0xFFB31217),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                syncingRemoteConfig = true
                                globalConfigRepository.refresh().onSuccess { fetched ->
                                    remoteDraft = fetched
                                    remoteConfigStatus = "Configuración remota actualizada."
                                }.onFailure {
                                    remoteConfigStatus = "No se pudo leer la configuración remota."
                                }
                                syncingRemoteConfig = false
                            }
                        },
                        enabled = !syncingRemoteConfig && !publishingRemoteConfig
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Recargar configuración remota",
                            tint = Color(0xFFC5D2E0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Banner global
                RemoteConfigSwitchRow(
                    label = "Banner global",
                    description = "Aviso HUD Death Note en el arranque y al volver a la app (descartable salvo crítico).",
                    checked = remoteDraft.bannerEnabled,
                    onCheckedChange = { remoteDraft = remoteDraft.copy(bannerEnabled = it) }
                )
                if (remoteDraft.bannerEnabled) {
                    OutlinedTextField(
                        value = remoteDraft.bannerText,
                        onValueChange = { if (it.length <= 300) remoteDraft = remoteDraft.copy(bannerText = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Texto del banner", fontSize = 12.sp) },
                        textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFB31217),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                            cursorColor = Color(0xFFB31217),
                            focusedContainerColor = Color(0xFF0B1220),
                            unfocusedContainerColor = Color(0xFF0B1220),
                            focusedLabelColor = Color(0xFFE8E0CF),
                            unfocusedLabelColor = Color(0xFFC5D2E0)
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("info" to "Info", "warning" to "Aviso", "critical" to "Crítico").forEach { (key, label) ->
                            SelectorChip(
                                label = label,
                                selected = remoteDraft.bannerSeverity == key,
                                onClick = { remoteDraft = remoteDraft.copy(bannerSeverity = key) }
                            )
                        }
                    }
                }

                // Actualización mínima / forzada
                RemoteConfigSwitchRow(
                    label = "Forzar actualización",
                    description = "Bloquea la app con la puerta de versión si minVersionCode > 0.",
                    checked = remoteDraft.forceUpdate,
                    onCheckedChange = { remoteDraft = remoteDraft.copy(forceUpdate = it) }
                )
                OutlinedTextField(
                    value = if (remoteDraft.minVersionCode == 0) "" else remoteDraft.minVersionCode.toString(),
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(9)
                        remoteDraft = remoteDraft.copy(minVersionCode = digits.toIntOrNull() ?: 0)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("versionCode mínimo (0 = sin bloqueo)", fontSize = 12.sp) },
                    textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFB31217),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                        cursorColor = Color(0xFFB31217),
                        focusedContainerColor = Color(0xFF0B1220),
                        unfocusedContainerColor = Color(0xFF0B1220),
                        focusedLabelColor = Color(0xFFE8E0CF),
                        unfocusedLabelColor = Color(0xFFC5D2E0)
                    )
                )
                OutlinedTextField(
                    value = remoteDraft.updateMessage,
                    onValueChange = { if (it.length <= 500) remoteDraft = remoteDraft.copy(updateMessage = it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Mensaje de actualización", fontSize = 12.sp) },
                    textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFB31217),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                        cursorColor = Color(0xFFB31217),
                        focusedContainerColor = Color(0xFF0B1220),
                        unfocusedContainerColor = Color(0xFF0B1220),
                        focusedLabelColor = Color(0xFFE8E0CF),
                        unfocusedLabelColor = Color(0xFFC5D2E0)
                    )
                )

                // Mantenimiento
                RemoteConfigSwitchRow(
                    label = "Modo mantenimiento",
                    description = "Bloquea a usuarios normales; el creador verificado conserva el bypass.",
                    checked = remoteDraft.maintenanceMode,
                    onCheckedChange = { remoteDraft = remoteDraft.copy(maintenanceMode = it) }
                )
                if (remoteDraft.maintenanceMode) {
                    OutlinedTextField(
                        value = remoteDraft.maintenanceMessage,
                        onValueChange = { if (it.length <= 500) remoteDraft = remoteDraft.copy(maintenanceMessage = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Mensaje de mantenimiento", fontSize = 12.sp) },
                        textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFB31217),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                            cursorColor = Color(0xFFB31217),
                            focusedContainerColor = Color(0xFF0B1220),
                            unfocusedContainerColor = Color(0xFF0B1220),
                            focusedLabelColor = Color(0xFFE8E0CF),
                            unfocusedLabelColor = Color(0xFFC5D2E0)
                        )
                    )
                }

                // Fuentes deshabilitadas remotamente
                Text(
                    "Fuentes desactivadas remotamente",
                    color = Color(0xFFE8E0CF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Override remoto sobre los interruptores manuales de la cadena de fuentes.",
                    color = Color(0xFFC5D2E0),
                    fontSize = 12.sp
                )
                SourceChainConfig.ORDERED_SOURCES.forEach { source ->
                    val remotelyOff = remoteDraft.disabledSources.contains(source)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(sourceDisplayName(source), color = Color(0xFFE8E0CF), fontSize = 12.sp)
                        Switch(
                            checked = remotelyOff,
                            onCheckedChange = { disabled ->
                                val next = remoteDraft.disabledSources.toMutableList()
                                if (disabled) {
                                    if (source !in next) next += source
                                } else {
                                    next.remove(source)
                                }
                                remoteDraft = remoteDraft.copy(disabledSources = next)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFE8E0CF),
                                checkedTrackColor = Color(0xFFB31217)
                            )
                        )
                    }
                }

                // Reglas del cuaderno remotas
                Text(
                    "Reglas del Cuaderno (rotación de tips)",
                    color = Color(0xFFE8E0CF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                remoteDraft.notebookRules.forEachIndexed { index, rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "• $rule",
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val next = remoteDraft.notebookRules.toMutableList()
                                if (index in next.indices) next.removeAt(index)
                                remoteDraft = remoteDraft.copy(notebookRules = next)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Quitar regla", tint = Color(0xFFC5D2E0), modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newNotebookRule,
                        onValueChange = { if (it.length <= GlobalConfigLogic.MAX_RULE_CHARS) newNotebookRule = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Nueva regla/tip para el Cuaderno", color = Color(0xFFA9BEE3), fontSize = 12.sp) },
                        textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFB31217),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                            cursorColor = Color(0xFFB31217),
                            focusedContainerColor = Color(0xFF0B1220),
                            unfocusedContainerColor = Color(0xFF0B1220)
                        )
                    )
                    OutlinedButton(
                        onClick = {
                            val clean = newNotebookRule.trim()
                            if (clean.isNotBlank() && remoteDraft.notebookRules.size < GlobalConfigLogic.MAX_RULES) {
                                remoteDraft = remoteDraft.copy(notebookRules = remoteDraft.notebookRules + clean)
                                newNotebookRule = ""
                            }
                        },
                        enabled = newNotebookRule.trim().isNotBlank(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Añadir", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                remoteConfigStatus?.let { status ->
                    Text(status, color = Color(0xFFC5D2E0), fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        if (!GlobalConfigLogic.canWriteRemoteConfig(user.email, user.isEmailVerified)) {
                            remoteConfigStatus = "Solo el Creador Oficial verificado puede publicar cambios."
                            return@Button
                        }
                        scope.launch {
                            publishingRemoteConfig = true
                            remoteConfigStatus = null
                            globalConfigRepository.publish(
                                config = remoteDraft,
                                actorEmail = user.email,
                                actorEmailVerified = user.isEmailVerified
                            ).onSuccess { saved ->
                                remoteDraft = saved
                                remoteConfigStatus = "Cambios publicados en app_config/global."
                            }.onFailure { error ->
                                remoteConfigStatus = error.localizedMessage ?: "No se pudo publicar la configuración."
                            }
                            publishingRemoteConfig = false
                        }
                    },
                    enabled = !publishingRemoteConfig && !syncingRemoteConfig,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB31217), contentColor = Color.White)
                ) {
                    if (publishingRemoteConfig) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Publicar interruptores remotos", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "El sello Creador Oficial solo se concede a la cuenta verificada configurada en CreatorConfig.",
                color = Color(0xFFA9BEE3),
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 20.dp)
            )
        }
    }

    accountActionError?.let { message ->
        AlertDialog(
            onDismissRequest = { accountActionError = null },
            containerColor = Color(0xFF111111),
            titleContentColor = Color(0xFFE8E0CF),
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("No se pudo actualizar la cuenta") },
            text = {
                Text(
                    text = "$message\n\nSi el problema continúa, publica las reglas actuales de Firestore " +
                        "y vuelve a iniciar sesión con la cuenta del Creador Oficial."
                )
            },
            confirmButton = {
                TextButton(onClick = { accountActionError = null }) {
                    Text("Entendido", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    pendingDisable?.let { target ->
        val cleanReason = disableReason.trim()
        val targetName = target.displayName.ifBlank {
            if (target.isGuest) "Invitado anónimo" else target.email.ifBlank { target.uid.take(8) }
        }
        AlertDialog(
            onDismissRequest = {
                if (togglingUid == null) {
                    pendingDisable = null
                    disableReason = ""
                }
            },
            containerColor = Color(0xFF111111),
            titleContentColor = Color(0xFFE8E0CF),
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("Inhabilitar usuario") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "¿Inhabilitar a $targetName? La app quedará bloqueada en su dispositivo " +
                            "y no podrá sincronizar hasta que lo vuelvas a habilitar."
                    )
                    OutlinedTextField(
                        value = disableReason,
                        onValueChange = { if (it.length <= 200) disableReason = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = {
                            Text("Motivo de la inhabilitación", fontSize = 12.sp)
                        },
                        placeholder = {
                            Text(
                                "Ej. incumplimiento de las normas",
                                color = Color(0xFFA9BEE3),
                                fontSize = 12.sp
                            )
                        },
                        supportingText = {
                            Text(
                                "Obligatorio (3-200 caracteres). Se guardará en la cuenta.",
                                color = Color(0xFFC5D2E0),
                                fontSize = 12.sp
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        textStyle = TextStyle(color = Color(0xFFE8E0CF), fontSize = 12.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFEF4444).copy(alpha = 0.75f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                            cursorColor = Color(0xFFEF4444),
                            focusedContainerColor = Color(0xFF0B1220),
                            unfocusedContainerColor = Color(0xFF0B1220),
                            focusedLabelColor = Color(0xFFFCA5A5),
                            unfocusedLabelColor = Color(0xFFC5D2E0)
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reason = cleanReason
                        pendingDisable = null
                        disableReason = ""
                        updateAccountDisabled(target, true, reason)
                    },
                    enabled = togglingUid == null && cleanReason.length >= 3
                ) {
                    Text("Inhabilitar", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDisable = null
                        disableReason = ""
                    },
                    enabled = togglingUid == null
                ) {
                    Text("Cancelar", color = Color(0xFFC5D2E0))
                }
            }
        )
    }
}

private fun auditTimestampLabel(ms: Long): String {
    if (ms <= 0L) return "fecha desconocida"
    return java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale("es", "ES"))
        .format(java.util.Date(ms))
}

@Composable
private fun AuditEntryRow(entry: CreatorAuditEntry) {
    val isDisable = entry.action == CreatorAuditAction.DISABLE
    val accent = if (isDisable) Color(0xFFEF4444) else Color(0xFF22C55E)
    val target = auditTargetLabel(entry)
    val targetDetail = when {
        entry.targetIsGuest -> "Invitado anónimo · ID ${entry.targetUid.take(8)}"
        entry.targetEmail.isNotBlank() -> entry.targetEmail
        else -> "ID ${entry.targetUid.take(8)}"
    }
    val actor = entry.byEmail.ifBlank { entry.byUid.take(12).ifBlank { "Creador" } }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0B1220))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${entry.action.label} a $target",
                color = Color(0xFFE8E0CF),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = auditTimestampLabel(entry.createdAt),
                color = Color(0xFFC5D2E0),
                fontSize = 12.sp
            )
        }
        Text(
            text = targetDetail,
            color = Color(0xFFC5D2E0),
            fontSize = 12.sp,
            maxLines = 1
        )
        if (isDisable && entry.reason.isNotBlank()) {
            Text(
                text = "Motivo: ${entry.reason}",
                color = Color(0xFFFCA5A5),
                fontSize = 12.sp,
                maxLines = 2
            )
        }
        Text(
            text = "Por: $actor",
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun AccountStatTile(
    label: String,
    value: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0B1220))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(vertical = 7.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value.toString(), color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text(text = label, color = Color(0xFFC5D2E0), fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun SelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFB31217),
                contentColor = Color.White
            )
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(label, color = Color(0xFFC5D2E0), fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun RemoteConfigSwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = Color(0xFFE8E0CF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFFC5D2E0), fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFFE8E0CF),
                checkedTrackColor = Color(0xFFB31217)
            )
        )
    }
}

@Composable
private fun DebugRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = Color(0xFFC5D2E0), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = Color(0xFFE8E0CF),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1.4f)
        )
    }
}
