package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.DrawLiveStatus
import com.example.data.repository.DynamicBoothCapCalculator
import com.example.data.repository.RestrictedNumberValidator
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun OperationsAndUsersScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    val isOwner = actor.roleEnum == UserRole.OWNER
    val isExecutive = actor.roleEnum.isExecutive
    val isAdmin = actor.roleEnum == UserRole.ADMINISTRATOR
    val canManageDraws = isExecutive || (isAdmin && actor.isExternalRental)

    // Dynamic tabs: Management/Owner get Winning Numbers ("Ganadores") left of "Usuarios";
    // Administrators get the Notifications panel ("Avisos") for Owner draw modifications & seller connectivity alerts.
    val unreadAdminNotifs = if (isAdmin) uiState.totalAdminUnreadNotificationsCount else 0
    val visibleTabs = remember(isExecutive, isAdmin, canManageDraws, unreadAdminNotifs) {
        buildList {
            if (isExecutive) add(5 to "Ganadores")
            if (isExecutive) add(7 to "Ventas Int.")
            add(0 to "Usuarios")
            if (isExecutive) add(4 to "Admins")
            add(1 to "Puestos")
            if (canManageDraws) add(2 to "Sorteos")
            if (isExecutive) add(3 to "Rifas")
            if (isAdmin) add(6 to if (unreadAdminNotifs > 0) "Avisos ($unreadAdminNotifs)" else "Avisos")
        }
    }
    val defaultTab = visibleTabs.firstOrNull()?.first ?: 0
    var subTab by remember(actor.id, isExecutive) { mutableIntStateOf(defaultTab) }
    if (visibleTabs.none { it.first == subTab }) {
        subTab = defaultTab
    }
    var userSearch by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf<UserRole?>(null) }
    var classificationFilter by remember { mutableStateOf<Boolean?>(null) } // null=Todos, false=Internos, true=Externos
    var earningsBlock by remember { mutableStateOf(EarningsTimeBlock.DAYS_7) }

    // Live system clock ticker (evaluates draw cutoffs every 15 seconds for winning number eligibility)
    var clockTick by remember { mutableLongStateOf(uiState.serverClock.currentServerMillis()) }
    LaunchedEffect(uiState.serverClock) {
        while (true) {
            clockTick = uiState.serverClock.currentServerMillis()
            delay(15_000L)
        }
    }

    var drawsSubView by remember(actor.id) { mutableIntStateOf(0) } // 0=Configuración, 1=Registro Diario (Owner/Management)
    val todayDateKey = remember(clockTick / 60_000L) {
        DailyDrawRegistryBuilder.dayKeyOf(clockTick)
    }
    LaunchedEffect(isExecutive, uiState.activeTenantId, uiState.scopedDraws.size, todayDateKey) {
        if (isExecutive) {
            viewModel.syncDailyDrawRegistry(clockTick)
        }
    }

    // Dialog triggers
    var showCreateUserDialog by remember { mutableStateOf(false) }
    var inspectingUser by remember { mutableStateOf<UserEntity?>(null) }
    var ownerEditingUser by remember { mutableStateOf<UserEntity?>(null) }
    var showCreateBoothDialog by remember { mutableStateOf(false) }
    var showBoothChangeHistoryDialog by remember { mutableStateOf(false) }
    var editingBooth by remember { mutableStateOf<BoothEntity?>(null) }
    var showCreateDrawDialog by remember { mutableStateOf(false) }
    var showDrawChangeHistoryDialog by remember { mutableStateOf(false) }
    var editingDraw by remember { mutableStateOf<DrawEntity?>(null) }
    var deletingDraw by remember { mutableStateOf<DrawEntity?>(null) }
    var showCreatePromoDialog by remember { mutableStateOf(false) }
    var showCreateRaffleDialog by remember { mutableStateOf(false) }
    var ownerEditingRaffle by remember { mutableStateOf<RaffleNameEntity?>(null) }

    var editingAdminQuota by remember { mutableStateOf<UserEntity?>(null) }
    var pendingOwner2FaDeleteUser by remember { mutableStateOf<UserEntity?>(null) }
    var pendingOwner2FaOfflineToggle by remember { mutableStateOf<Pair<UserEntity, Boolean>?>(null) }
    var expandingLimitBooth by remember { mutableStateOf<BoothEntity?>(null) }
    var inspectingBoothHistory by remember { mutableStateOf<BoothEntity?>(null) }
    var declaringWinnerDraw by remember { mutableStateOf<DrawEntity?>(null) }

    val baseUsers = remember(isExecutive, uiState.users, uiState.scopedUsers) {
        if (isExecutive) uiState.users else uiState.scopedUsers
    }
    val visibleUsers = remember(baseUsers, userSearch, roleFilter, classificationFilter) {
        baseUsers.filter { u ->
            (roleFilter == null || u.roleEnum == roleFilter) &&
                (classificationFilter == null || u.isExternalRental == classificationFilter) &&
                (userSearch.isBlank() ||
                    u.fullName.contains(userSearch, ignoreCase = true) ||
                    u.username.contains(userSearch, ignoreCase = true) ||
                    u.idNumber.contains(userSearch, ignoreCase = true) ||
                    u.assignedRaffleName.contains(userSearch, ignoreCase = true) ||
                    u.assignedBoothName.contains(userSearch, ignoreCase = true))
        }
    }
    val visibleBooths = remember(isExecutive, uiState.booths, uiState.scopedBooths, classificationFilter) {
        val src = if (isExecutive) uiState.booths else uiState.scopedBooths
        src.filter { b -> classificationFilter == null || b.isExternalRental == classificationFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            if (visibleTabs.size <= 4) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    visibleTabs.forEachIndexed { idx, (tabId, label) ->
                        val tag = when (tabId) {
                            5 -> "ops_tab_winners"
                            7 -> "ops_tab_internal_sales"
                            0 -> "ops_tab_users"
                            1 -> "ops_tab_booths"
                            2 -> "ops_tab_draws"
                            4 -> "ops_tab_admins"
                            6 -> "ops_tab_admin_notifications"
                            else -> "ops_tab_raffles"
                        }
                        SegmentedButton(
                            selected = subTab == tabId,
                            onClick = { subTab = tabId },
                            shape = SegmentedButtonDefaults.itemShape(idx, visibleTabs.size),
                            modifier = Modifier.testTag(tag)
                        ) { Text(label, maxLines = 1) }
                    }
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleTabs, key = { it.first }) { (tabId, label) ->
                        val tag = when (tabId) {
                            5 -> "ops_tab_winners"
                            7 -> "ops_tab_internal_sales"
                            0 -> "ops_tab_users"
                            1 -> "ops_tab_booths"
                            2 -> "ops_tab_draws"
                            4 -> "ops_tab_admins"
                            6 -> "ops_tab_admin_notifications"
                            else -> "ops_tab_raffles"
                        }
                        val tabIcon = when (tabId) {
                            5 -> Icons.Default.EmojiEvents
                            7 -> Icons.Default.ReceiptLong
                            0 -> Icons.Default.People
                            1 -> Icons.Default.Storefront
                            2 -> Icons.Default.ConfirmationNumber
                            4 -> Icons.Default.AdminPanelSettings
                            6 -> if (unreadAdminNotifs > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications
                            else -> Icons.Default.WorkspacePremium
                        }
                        FilterChip(
                            selected = subTab == tabId,
                            onClick = { subTab = tabId },
                            leadingIcon = {
                                Icon(
                                    imageVector = tabIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag(tag)
                        )
                    }
                }
            }
        }

        // Actionable Unread Draw-Modification Notification Banner for Administrators
        if (isAdmin && unreadAdminNotifs > 0 && subTab != 6) {
            item(key = "admin_unread_draw_mod_banner") {
                ElevatedCard(
                    onClick = { subTab = 6 },
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = RiskAmberContainer.copy(alpha = 0.85f)
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_unread_notifications_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Notificaciones sin leer",
                            tint = RiskAmber
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tiene $unreadAdminNotifs aviso(s) de sorteo modificado por el Dueño",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Toque para ver fecha, sorteo, modificados y omitidos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Abrir avisos",
                            tint = RiskAmber
                        )
                    }
                }
            }
        }

        if (subTab == 6 && isAdmin) {
            adminDrawNotificationsItems(
                uiState = uiState,
                viewModel = viewModel,
                admin = actor
            )
        } else if (subTab == 5 && isExecutive) {
            executiveWinningNumbersItems(
                uiState = uiState,
                viewModel = viewModel,
                actor = actor,
                serverNowMillis = clockTick
            )
        } else if (subTab == 7 && isExecutive) {
            ownerInternalBoothSalesItems(
                uiState = uiState,
                actor = actor,
                serverNowMillis = clockTick
            )
        } else if (subTab == 0) {
            // Centralized Administration Panel (Management & Owner) / Admin Seller Directory
            item {
                SectionHeader(
                    title = if (isExecutive) "Panel Centralizado de Administración" else "Mis Vendedores y Rotadores",
                    subtitle = when {
                        isAdmin -> {
                            val used = uiState.scopedUsers.count { (it.administratorId == actor.id || it.createdByUserId == actor.id) && it.roleEnum.isStandardSeller }
                            "Sus usuarios heredan su clasificación • ID Admin: ${actor.id.take(8).uppercase()} • Cuota 1:1: $used/${actor.maxBoothQuota}"
                        }
                        isOwner -> "Control global Dueño • Consulta de perfiles, ganancias por bloque y edición/eliminación 2FA"
                        else -> "Gerencia: creación y consulta de perfiles y ganancias • Edición exclusiva del Dueño (2FA)"
                    },
                    action = {
                        Button(
                            onClick = { showCreateUserDialog = true },
                            modifier = Modifier.testTag("open_create_user_btn")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Nuevo")
                        }
                    }
                )
            }

            if (isAdmin) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Clasificación y Rifa heredadas:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ClassificationBadge(isExternal = actor.isExternalRental, companyName = actor.externalCompanyName)
                            }
                            if (actor.assignedRaffleName.isNotBlank()) {
                                Text(
                                    text = "Rifa Oficial Asignada: ${actor.assignedRaffleName}${if (!actor.isExternalRental) " • Gestión de Sorteos reservada a Gerencia/Dueño" else " • Sorteos habilitados en entorno externo"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Visibilidad Restringida (Departamento del Usuario): Solo visualiza y gestiona Vendedores/Rotadores creados bajo su ID (${actor.id.take(8).uppercase()}). El acceso global es exclusivo de Gerencia y Dueño.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Time-Blocked Earnings Summary (Centralized Administration Panel for Management & Owner)
            if (isExecutive) {
                item {
                    TimeBlockedEarningsCard(
                        filteredUsers = visibleUsers,
                        allUsers = uiState.users,
                        allBooths = uiState.booths,
                        allTickets = uiState.tickets,
                        allDraws = uiState.draws,
                        selectedBlock = earningsBlock,
                        onSelectBlock = { earningsBlock = it },
                        onInspectUser = { inspectingUser = it }
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = userSearch,
                    onValueChange = { userSearch = it },
                    placeholder = { Text("Buscar por nombre, usuario o cédula...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("user_search_input")
                )
            }

            if (isExecutive) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = classificationFilter == null,
                                onClick = { classificationFilter = null },
                                label = { Text("Todos (${baseUsers.size})") },
                                modifier = Modifier.testTag("filter_class_all")
                            )
                        }
                        item {
                            FilterChip(
                                selected = classificationFilter == false,
                                onClick = { classificationFilter = if (classificationFilter == false) null else false },
                                label = { Text("Internos (${baseUsers.count { !it.isExternalRental }})") },
                                modifier = Modifier.testTag("filter_class_internal")
                            )
                        }
                        item {
                            FilterChip(
                                selected = classificationFilter == true,
                                onClick = { classificationFilter = if (classificationFilter == true) null else true },
                                label = { Text("Externos / Renta (${baseUsers.count { it.isExternalRental }})") },
                                modifier = Modifier.testTag("filter_class_external")
                            )
                        }
                    }
                }
            }

            item {
                val filterableRoles = if (isAdmin) {
                    listOf(UserRole.SELLER, UserRole.ROTATOR)
                } else {
                    UserRole.entries
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = roleFilter == null,
                            onClick = { roleFilter = null },
                            label = { Text("Todas las Categorías") },
                            modifier = Modifier.testTag("filter_role_all")
                        )
                    }
                    items(filterableRoles) { role ->
                        FilterChip(
                            selected = roleFilter == role,
                            onClick = { roleFilter = if (roleFilter == role) null else role },
                            label = { Text(role.labelEs) },
                            modifier = Modifier.testTag("filter_role_${role.name.lowercase()}")
                        )
                    }
                }
            }

            items(visibleUsers, key = { it.id }) { target ->
                ElevatedCard(
                    onClick = { inspectingUser = target },
                    modifier = Modifier.fillMaxWidth().testTag("user_card_${target.username}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(target.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "@${target.username} • Cédula: ${target.idNumber.ifBlank { "N/A" }} • ${if (target.isActive) "Activo" else "SUSPENDIDO"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (target.isActive) RiskGreen else RiskRed
                                )
                                Text(
                                    "Creado: ${formatTimestampEs(target.createdAt)} • Pago: ${target.compEnum.labelEs}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                RoleChip(role = target.roleEnum, isExternal = target.isExternalRental)
                                ClassificationBadge(
                                    isExternal = target.isExternalRental,
                                    companyName = target.externalCompanyName
                                )
                            }
                        }

                        // Metadata details (Mutually Exclusive Compensation + Inherited Official Raffle)
                        val meta = buildList {
                            if (target.assignedRaffleName.isNotBlank()) {
                                add("Rifa: ${target.assignedRaffleName}")
                            }
                            if (target.roleEnum == UserRole.ADMINISTRATOR) {
                                val boothCnt = uiState.booths.count { it.adminId == target.id }
                                add("Puestos: $boothCnt/${target.maxBoothQuota}")
                                add("Gastos Op: ${target.operationalExpensePct}%")
                            }
                            if (target.compEnum == CompensationType.PERCENTAGE) {
                                add("Comisión: ${target.commissionPct}%")
                            } else {
                                add("Fijo: C$ ${target.dailyWage.toInt()} (T1:${target.shift1Wage.toInt()}/T2:${target.shift2Wage.toInt()}/T3:${target.shift3Wage.toInt()})")
                            }
                            if (target.roleEnum.isStandardSeller && target.administratorId.isNotBlank()) {
                                add("Admin ID: ${target.administratorId.take(8).uppercase()}")
                            }
                            if (target.isOfflineMode && target.roleEnum.isStandardSeller) {
                                add("OFFLINE (${if (target.offlineActiveAllowed) "Permitido" else "BLOQUEADO"})")
                            }
                        }.joinToString(" • ")

                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        if (target.roleEnum.isStandardSeller) {
                            val resolvedBoothName = target.assignedBoothName.ifBlank {
                                uiState.booths.firstOrNull { it.assignedSellerId == target.id }?.name.orEmpty()
                            }
                            val hasBooth = resolvedBoothName.isNotBlank()
                            Surface(
                                color = if (hasBooth) ImperialTeal.copy(alpha = 0.14f) else RiskAmber.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("user_assigned_booth_${target.username}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hasBooth) Icons.Default.Storefront else Icons.Default.Store,
                                        contentDescription = "Puesto asignado",
                                        tint = if (hasBooth) ImperialTeal else RiskAmber,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (hasBooth) {
                                            "Puesto Asignado: $resolvedBoothName"
                                        } else {
                                            "Sin puesto asignado (Disponible)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (hasBooth) ImperialTeal else RiskAmber
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { inspectingUser = target },
                                modifier = Modifier.weight(1f).testTag("inspect_user_${target.username}")
                            ) {
                                Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Perfil")
                            }

                            // Owner-Exclusive Editing (Mandatory 2FA); Management is strictly create + view only
                            if (isOwner) {
                                FilledTonalButton(
                                    onClick = { ownerEditingUser = target },
                                    modifier = Modifier.weight(1f).testTag("owner_edit_user_btn_${target.username}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Editar 2FA")
                                }
                            }

                            if (target.roleEnum != UserRole.OWNER && (isExecutive || isAdmin)) {
                                OutlinedButton(
                                    onClick = { viewModel.toggleUserAccess(target, !target.isActive) },
                                    modifier = Modifier.weight(1f).testTag("toggle_access_${target.username}")
                                ) {
                                    Text(if (target.isActive) "Revocar" else "Activar")
                                }
                            }

                            if (isExecutive && target.roleEnum == UserRole.ADMINISTRATOR) {
                                IconButton(
                                    onClick = { editingAdminQuota = target },
                                    modifier = Modifier.testTag("owner_quota_btn_${target.username}")
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = "Cuota y % gastos", tint = ImperialTeal)
                                }
                            }

                            if (isOwner && target.isOfflineMode) {
                                IconButton(
                                    onClick = { pendingOwner2FaOfflineToggle = target to !target.offlineActiveAllowed },
                                    modifier = Modifier.testTag("owner_offline_toggle_${target.username}")
                                ) {
                                    Icon(
                                        if (target.offlineActiveAllowed) Icons.Default.WifiOff else Icons.Default.Wifi,
                                        contentDescription = "Estado Offline (2FA)",
                                        tint = BurnishedGold
                                    )
                                }
                            }

                            // Permanent Deletion: Strictly Owner-Only with mandatory 2FA
                            if (isOwner && target.roleEnum != UserRole.OWNER) {
                                IconButton(
                                    onClick = { pendingOwner2FaDeleteUser = target },
                                    modifier = Modifier.testTag("owner_delete_user_${target.username}")
                                ) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = "Eliminar usuario (Dueño 2FA)", tint = RiskRed)
                                }
                            }
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            // Booths (Puestos de Venta): Administrator-Exclusive Creation & Configuration; Management/Owner Supervise & Delete
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Impresión Física Global de Boletos", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (uiState.systemPrefs.globalPhysicalPrintEnabled)
                                    "Activa en terminales habilitados"
                                else "Papel Cero: Solo recibo digital, QR y WhatsApp",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.systemPrefs.globalPhysicalPrintEnabled,
                            onCheckedChange = { viewModel.toggleGlobalPhysicalPrint(it) },
                            modifier = Modifier.testTag("global_print_toggle_switch")
                        )
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Puestos de Venta (${visibleBooths.size})",
                    subtitle = if (isAdmin) {
                        val used = uiState.scopedBooths.size
                        "Creación y gestión exclusiva de Administradores • Cuota: $used/${actor.maxBoothQuota}"
                    } else {
                        "Solo Administradores crean/gestionan puestos • Eliminación permanente exclusiva Gerencia/Dueño"
                    },
                    action = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isAdmin) {
                                FilledTonalIconButton(
                                    onClick = { showBoothChangeHistoryDialog = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("view_booth_change_history_btn")
                                ) {
                                    Icon(
                                        Icons.Default.History,
                                        contentDescription = "Ver registro de creación y modificación de puestos"
                                    )
                                }
                                Button(
                                    onClick = {
                                        editingBooth = null
                                        showCreateBoothDialog = true
                                    },
                                    modifier = Modifier.testTag("open_create_booth_btn")
                                ) {
                                    Icon(Icons.Default.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Puesto")
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { showBoothChangeHistoryDialog = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("view_booth_change_history_btn")
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Registro (${uiState.scopedBoothChangeHistory.size})")
                                }
                            }
                        }
                    }
                )
            }

            if (isExecutive) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Policy, contentDescription = null, tint = ImperialTeal)
                            Text(
                                text = "Normativa de Gobernanza: La creación y configuración de puestos es facultad exclusiva de los Administradores. Gerencia y Dueño supervisan y conservan eliminación permanente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (visibleBooths.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (isAdmin) {
                                "Aún no tiene puestos creados. Primero cree un Vendedor/Rotador y luego pulse '+ Puesto' para configurar nombre, sorteos, ícono de recibo, vendedor y límite."
                            } else {
                                "No hay puestos registrados en esta vista. Los Administradores son responsables de crear y configurar sus puestos dentro de su cuota asignada."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(visibleBooths, key = { it.id }) { booth ->
                val lookupUsers = if (isExecutive) uiState.users else (uiState.scopedUsers + actor)
                val lookupTickets = if (isExecutive) uiState.tickets else uiState.scopedTickets
                val lookupDraws = if (isExecutive) uiState.draws else uiState.scopedDraws
                val sellerName = lookupUsers.firstOrNull { it.id == booth.assignedSellerId }?.fullName ?: "Sin asignar"
                val adminOwner = lookupUsers.firstOrNull { it.id == booth.adminId }
                val boothSales = lookupTickets.filter { !it.isVoided && it.boothId == booth.id }.sumOf { it.amount }
                val associatedDrawNames = lookupDraws
                    .filter { it.id in booth.permittedDrawIds }
                    .joinToString(", ") { d ->
                        val localCap = booth.localSalesCapForDraw(d.id)
                        "${d.name} (${formatMoney(localCap)})"
                    }
                    .ifBlank { "${booth.permittedDrawIds.size} sorteos" }

                ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("booth_card_${booth.id}")) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Identifying Custom Booth Logo (or Receipt Icon Fallback) Badge
                                Surface(
                                    shape = CircleShape,
                                    color = if (booth.isExternalRental) RestrictedPurple.copy(alpha = 0.16f) else ImperialTeal.copy(alpha = 0.16f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (booth.isExternalRental) RestrictedPurple.copy(alpha = 0.5f) else ImperialTeal.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        BoothLogoImage(
                                            logoData = booth.customLogoUri,
                                            contentDescription = "Logo del puesto ${booth.name}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Storefront,
                                                contentDescription = "Puesto ${booth.name}",
                                                tint = if (booth.isExternalRental) RestrictedPurple else ImperialTeal,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                                Column {
                                    if (booth.raffleName.isNotBlank()) {
                                        Text(
                                            text = "Rifa: ${booth.raffleName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(booth.name, style = MaterialTheme.typography.titleMedium)
                                        Surface(
                                            color = MidnightNavy.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                            modifier = Modifier.testTag("booth_code_badge_${booth.id}")
                                        ) {
                                            Text(
                                                text = "ID: ${booth.displayBoothCode}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "${booth.location} • Vendedor: $sellerName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (adminOwner != null) {
                                        Text(
                                            "Admin: ${adminOwner.fullName} • ${if (booth.customLogoUri.isNotBlank()) "Logo Guardado en BD" else "Sin logo cargado"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (booth.customLogoUri.isNotBlank()) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = if (booth.isSuspended) RiskRedContainer else RiskGreenContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (booth.isSuspended) "SUSPENDIDO" else "ACTIVO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (booth.isSuspended) RiskRed else RiskGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                ClassificationBadge(
                                    isExternal = booth.isExternalRental,
                                    companyName = booth.externalCompanyName
                                )
                            }
                        }

                        Text(
                            text = "Venta: ${formatMoney(boothSales)} • Máx. Nº/Boleto: ${formatMoney(booth.salesLimit)}${if (booth.isLimitTemporary) " (Temp.)" else ""} • ${booth.capModeEnum.labelEs}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (booth.isLimitTemporary) {
                            Surface(
                                color = RiskAmber.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "TOPE MÁXIMO TEMPORAL ACTIVO EN EL SISTEMA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskAmber,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "Topes de Premio Local por Sorteo: $associatedDrawNames",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Régimen: ${booth.salesRegimeEnum.labelEs} • Impresión Física: ${if (booth.physicalPrintEnabled) "ON" else "OFF"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (booth.capModeEnum == CapMode.DYNAMIC) {
                            val dynamicEvaluations = remember(booth, lookupDraws, uiState.finishedDrawRecords) {
                                DynamicBoothCapCalculator.computeDynamicLimitsForBooth(
                                    booth = booth,
                                    tenantDraws = lookupDraws,
                                    finishedRecords = uiState.finishedDrawRecords
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Tope Dinámico Automático (Validación diaria • Promedio últimos 3 sorteos del mismo nombre • Mín. C$ 5,000)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ImperialTeal
                                    )
                                    if (dynamicEvaluations.isEmpty()) {
                                        Text(
                                            text = "Sin sorteos locales asociados para calcular.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        dynamicEvaluations.values.forEach { eval ->
                                            val activeLocalCap = booth.localSalesCapForDraw(eval.drawId)
                                            val hasTempOverride = booth.isLimitTemporary &&
                                                abs(activeLocalCap - eval.adjustedDynamicCap) > 0.01
                                            val sampleLabel = if (eval.sampleCount > 0) {
                                                "Últ. ${eval.sampleCount}: suma ${formatMoney(eval.sumOfLastDraws)} • prom. ${formatMoney(eval.averageAmount)}"
                                            } else {
                                                "Sin historial previo (mínimo aplicado)"
                                            }
                                            Text(
                                                text = if (hasTempOverride) {
                                                    "• ${eval.drawName}: Tope Temporal ${formatMoney(activeLocalCap)} (Dinámico base: ${formatMoney(eval.adjustedDynamicCap)})"
                                                } else {
                                                    "• ${eval.drawName}: $sampleLabel → Tope ${formatMoney(eval.adjustedDynamicCap)}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (hasTempOverride) FontWeight.Bold else FontWeight.Normal,
                                                color = if (hasTempOverride) RiskAmber else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    val lastDailyKey = uiState.systemPrefs.lastDynamicCapValidationDayKey
                                    if (lastDailyKey.isNotBlank()) {
                                        Text(
                                            text = "Actualización automática diaria aplicada ($lastDailyKey)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Strictly Administrator-only booth configuration controls
                            if (isAdmin && booth.adminId == actor.id) {
                                FilledTonalButton(
                                    onClick = {
                                        editingBooth = booth
                                        showCreateBoothDialog = true
                                    },
                                    modifier = Modifier.weight(1f).testTag("admin_edit_booth_${booth.id}")
                                ) { Text("Editar") }

                                OutlinedButton(
                                    onClick = { expandingLimitBooth = booth },
                                    modifier = Modifier.weight(1f).testTag("admin_booth_temp_cap_${booth.id}")
                                ) { Text("Tope +") }

                                OutlinedButton(
                                    onClick = {
                                        viewModel.updateBoothConfig(
                                            booth = booth,
                                            salesRegime = booth.salesRegimeEnum,
                                            capMode = booth.capModeEnum,
                                            physicalPrintEnabled = booth.physicalPrintEnabled,
                                            isSuspended = !booth.isSuspended
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (booth.isSuspended) "Activar" else "Susp.") }

                                IconButton(
                                    onClick = { inspectingBoothHistory = booth },
                                    modifier = Modifier.testTag("booth_history_${booth.id}")
                                ) {
                                    Icon(Icons.Default.History, contentDescription = "Bitácora de movimientos del puesto", tint = ImperialTeal)
                                }
                            } else if (isExecutive) {
                                Text(
                                    text = "Supervisión ejecutiva • Bitácora y eliminación",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { inspectingBoothHistory = booth },
                                    modifier = Modifier.testTag("booth_history_${booth.id}")
                                ) {
                                    Icon(Icons.Default.History, contentDescription = "Bitácora de movimientos del puesto", tint = ImperialTeal)
                                }
                                IconButton(
                                    onClick = { viewModel.deleteBoothPermanently(booth) },
                                    modifier = Modifier.testTag("exec_delete_booth_${booth.id}")
                                ) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = "Eliminar puesto", tint = RiskRed)
                                }
                            }
                        }
                    }
                }
            }

            // Targeted Promotions by Booth
            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader(
                    title = "Promociones Segmentadas por Puesto",
                    subtitle = "Al revocar una promoción desaparece automáticamente del terminal del vendedor",
                    action = {
                        FilledTonalButton(
                            onClick = { showCreatePromoDialog = true },
                            enabled = uiState.scopedBooths.isNotEmpty(),
                            modifier = Modifier.testTag("open_create_promo_btn")
                        ) { Text("+ Promo") }
                    }
                )
            }

            items(uiState.scopedPromotions, key = { it.id }) { promo ->
                val bName = uiState.scopedBooths.firstOrNull { it.id == promo.targetBoothId }?.name ?: "Puesto"
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${promo.title} ($bName)", style = MaterialTheme.typography.titleSmall)
                            Text(promo.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { viewModel.revokePromotion(promo) }) {
                            Text("Revocar", color = RiskRed)
                        }
                    }
                }
            }
        } else if (subTab == 2 && canManageDraws) {
            // Consolidated Draw Management Panel (Management, Owner, and External Rental Administrators ONLY)
            item {
                SectionHeader(
                    title = "Panel Consolidado de Gestión de Sorteos",
                    subtitle = when {
                        isAdmin && actor.isExternalRental ->
                            "Entorno Externo Aislado (${actor.externalCompanyName.ifBlank { "Renta SaaS" }}) • Ordenados por hora (menor a mayor) • Solo Dueño puede eliminar"
                        isOwner ->
                            "Dueño: puede agregar, eliminar y modificar sorteos ACTIVOS de la fecha actual • Ordenados por hora (menor a mayor)"
                        else ->
                            "Gerencia: solo puede agregar y ver sorteos • Modificación (activos hoy) y eliminación exclusivas del Dueño"
                    },
                    action = {
                        if (canManageDraws) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalIconButton(
                                    onClick = { showDrawChangeHistoryDialog = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("view_draw_change_history_btn")
                                ) {
                                    Icon(
                                        Icons.Default.History,
                                        contentDescription = "Ver registro de sorteos agregados o modificados"
                                    )
                                }
                                Button(
                                    onClick = {
                                        editingDraw = null
                                        showCreateDrawDialog = true
                                    },
                                    modifier = Modifier.testTag("open_create_draw_btn")
                                ) {
                                    Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sorteo")
                                }
                            }
                        }
                    }
                )
            }

            if (isExecutive) {
                item {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("executive_draws_subview_selector")
                    ) {
                        SegmentedButton(
                            selected = drawsSubView == 0,
                            onClick = { drawsSubView = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("executive_draws_config_tab")
                        ) {
                            Text("Sorteos (${uiState.scopedDraws.size})")
                        }
                        SegmentedButton(
                            selected = drawsSubView == 1,
                            onClick = {
                                drawsSubView = 1
                                viewModel.syncDailyDrawRegistry(clockTick)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("executive_draws_daily_registry_tab")
                        ) {
                            Text("Registro Diario (${uiState.scopedDailyDrawRegistry.size})")
                        }
                    }
                }
            }

            if (isExecutive && drawsSubView == 1) {
                dailyDrawRegistryItems(
                    entries = uiState.scopedDailyDrawRegistry,
                    configuredDraws = uiState.scopedDraws,
                    serverNowMillis = clockTick
                )
            } else {
            if (uiState.scopedDraws.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay sorteos configurados. Pulse '+ Sorteo' para crear un sorteo diario con nombre y color únicos.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            val sortedScopedDraws = uiState.scopedDraws.sortedWith(
                compareBy<DrawEntity>(
                    { draw ->
                        val hm = RestrictedNumberValidator.parseCutoffHourMinute(draw.cutoffTime)
                        if (hm != null) hm.first * 60 + hm.second else Int.MAX_VALUE
                    },
                    { it.name.lowercase() }
                )
            )

            items(sortedScopedDraws, key = { it.id }) { draw ->
                val todayDailyEntry = uiState.scopedDailyDrawRegistry.firstOrNull {
                    it.drawId == draw.id && it.drawDateKey == todayDateKey
                }
                val effectiveStatus = DailyDrawRegistryBuilder.effectiveDrawStatus(
                    draw = draw,
                    serverNowMillis = clockTick,
                    todayRegistryEntry = todayDailyEntry,
                    targetDateKey = todayDateKey
                )
                val effectiveWinningNumber = todayDailyEntry?.winningNumber?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (todayDailyEntry == null) draw.winningNumber?.trim()?.takeIf { it.isNotBlank() } else null
                val isDrawDeclared = effectiveStatus == DailyDrawRegistryBuilder.STATUS_DECLARED
                val isDrawFinished = effectiveStatus == DailyDrawRegistryBuilder.STATUS_CLOSED
                val isDrawActiveToday = effectiveStatus == DailyDrawRegistryBuilder.STATUS_ACTIVE
                val canDeclareWinner = canManageDraws && isDrawFinished && !isDrawDeclared
                val statusLabel = when (effectiveStatus) {
                    DailyDrawRegistryBuilder.STATUS_DECLARED ->
                        if (effectiveWinningNumber != null) "DECLARADO • Nº $effectiveWinningNumber" else "DECLARADO"
                    DailyDrawRegistryBuilder.STATUS_CLOSED -> "FINALIZADO"
                    else -> "ACTIVO"
                }
                val statusBg = when (effectiveStatus) {
                    DailyDrawRegistryBuilder.STATUS_DECLARED -> RiskGreenContainer
                    DailyDrawRegistryBuilder.STATUS_CLOSED -> RiskAmberContainer
                    else -> InfoBlue.copy(alpha = 0.16f)
                }
                val statusFg = when (effectiveStatus) {
                    DailyDrawRegistryBuilder.STATUS_DECLARED -> RiskGreen
                    DailyDrawRegistryBuilder.STATUS_CLOSED -> DeepInkText
                    else -> InfoBlue
                }

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(draw.colorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = effectiveWinningNumber ?: draw.cutoffTime,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column {
                                    Text(draw.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Cierre ${draw.cutoffTime} • Pérdida Máx/Nº ${formatMoney(draw.maxTotalRiskCap)} • Premio Equiv. ${draw.payoutMultiplier.toInt()}x",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isExecutive && todayDailyEntry != null) {
                                        Text(
                                            "ID Diario Hoy: ${todayDailyEntry.dailyIdentifier} • ${todayDailyEntry.drawDateKey}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = ImperialTeal
                                        )
                                    }
                                    if (draw.isAutoBlocked) {
                                        Text(
                                            "BLOQUEADO POR LÍMITE MÁXIMO DE RIESGO",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskRed
                                        )
                                    }
                                }
                            }
                            Surface(color = statusBg, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        val isManager = actor.roleEnum == UserRole.MANAGEMENT

                        if (canManageDraws) {
                            if (isManager) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Solo lectura: Gerencia puede agregar y ver sorteos. Modificación y eliminación exclusivas del Dueño.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                val canEditThisDraw = if (isOwner) isDrawActiveToday else (isAdmin && actor.isExternalRental)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        enabled = canEditThisDraw,
                                        onClick = {
                                            editingDraw = draw
                                            showCreateDrawDialog = true
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("edit_draw_btn_${draw.id}")
                                    ) {
                                        Icon(
                                            if (canEditThisDraw) Icons.Default.Edit else Icons.Default.LockClock,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            when {
                                                canEditThisDraw -> "Editar"
                                                isDrawDeclared -> "Declarado"
                                                else -> "Finalizado"
                                            }
                                        )
                                    }

                                    if (!isExecutive && !isDrawDeclared) {
                                        FilledTonalButton(
                                            enabled = canDeclareWinner,
                                            onClick = { declaringWinnerDraw = draw },
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .heightIn(min = 48.dp)
                                                .testTag("declare_winner_btn_${draw.id}")
                                        ) {
                                            Icon(
                                                if (canDeclareWinner) Icons.Default.EmojiEvents else Icons.Default.LockClock,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Ganador")
                                        }
                                    }

                                    if (isOwner) {
                                        IconButton(
                                            onClick = { deletingDraw = draw },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("delete_draw_btn_${draw.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Eliminar sorteo",
                                                tint = RiskRed
                                            )
                                        }
                                    }
                                }

                                if (isOwner && !isDrawActiveToday) {
                                    Text(
                                        text = "Edición bloqueada: solo el Dueño puede modificar la información y el límite de riesgo/pérdida mientras el sorteo esté ACTIVO en la fecha actual.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (!isExecutive && isDrawActiveToday) {
                                    Text(
                                        text = "Declaración de ganador bloqueada mientras el sorteo está ACTIVO (habilitada tras las ${draw.cutoffTime}).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        } else if (subTab == 3 && isExecutive) {
            // Exclusive Official Raffle Name Catalog Management Panel (Management & Owner ONLY)
            item {
                SectionHeader(
                    title = "Catálogo Oficial de Nombres de Rifa (${uiState.raffleNames.size})",
                    subtitle = if (isOwner) {
                        "Dueño: puede agregar rifas y modificar existentes con 2FA • Eliminación prohibida por normativa"
                    } else {
                        "Gerencia: puede agregar rifas oficiales • Modificación exclusiva del Dueño (2FA) • Eliminación prohibida"
                    },
                    action = {
                        Button(
                            onClick = { showCreateRaffleDialog = true },
                            modifier = Modifier.testTag("open_create_raffle_btn")
                        ) {
                            Icon(Icons.Default.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rifa")
                        }
                    }
                )
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Gobernanza de Rifas: Gerencia y Dueño crean el catálogo oficial. Solo el Dueño (con 2FA) puede renombrar rifas existentes. Ningún rol puede eliminar rifas. Los Administradores solo seleccionan de este catálogo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (uiState.raffleNames.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Aún no hay Nombres de Rifa oficiales. Pulse '+ Rifa' para agregar el primer nombre oficial.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(uiState.raffleNames, key = { it.id }) { raffle ->
                val linkedAdminsCount = uiState.users.count { it.roleEnum == UserRole.ADMINISTRATOR && it.assignedRaffleId == raffle.id }
                val linkedBoothsCount = uiState.booths.count { it.raffleId == raffle.id }
                ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("raffle_card_${raffle.id}")) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(raffle.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Creado: ${formatTimestampEs(raffle.createdAt)} • Por: ${raffle.createdByName.ifBlank { "Sistema" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Administradores asignados: $linkedAdminsCount • Puestos vinculados: $linkedBoothsCount",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isOwner) {
                            FilledTonalButton(
                                onClick = { ownerEditingRaffle = raffle },
                                modifier = Modifier.testTag("owner_edit_raffle_btn_${raffle.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Modificar Rifa (Dueño 2FA)", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Editar 2FA")
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Solo Lectura",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else if (subTab == 4 && isExecutive) {
            adminOversightItems(
                uiState = uiState,
                isOwner = isOwner,
                classificationFilter = classificationFilter,
                onClassificationFilterChange = { classificationFilter = it },
                onCreateAdminClick = { showCreateUserDialog = true },
                onInspectAdmin = { inspectingUser = it },
                onEditAdminQuota = { editingAdminQuota = it },
                onToggleAdminAccess = { target, active -> viewModel.toggleUserAccess(target, active) },
                onToggleExternalTenant = { tenantId, label, active ->
                    viewModel.toggleTenantStatus(tenantId, label, active)
                },
                onOwnerEditAdmin = { ownerEditingUser = it },
                onOwnerDeleteAdmin = { pendingOwner2FaDeleteUser = it }
            )
        }
    }

    // --- Dialog: Add Official Raffle Name (Management & Owner ONLY) ---
    if (showCreateRaffleDialog && isExecutive) {
        var newRaffleName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateRaffleDialog = false },
            title = { Text("Agregar Nombre de Rifa Oficial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Este nombre oficial quedará disponible en el catálogo para asignar a Administradores y Puestos de Venta. No podrá ser eliminado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newRaffleName,
                        onValueChange = { newRaffleName = it },
                        label = { Text("Nombre Oficial de la Rifa *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("create_raffle_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newRaffleName.trim().length >= 2,
                    onClick = {
                        viewModel.createRaffleName(newRaffleName.trim())
                        showCreateRaffleDialog = false
                    },
                    modifier = Modifier.testTag("create_raffle_confirm_btn")
                ) { Text("Agregar Rifa") }
            },
            dismissButton = { TextButton(onClick = { showCreateRaffleDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Owner-Exclusive Edit Official Raffle Name (Mandatory 2FA; Zero Deletion) ---
    val editRaffle = ownerEditingRaffle
    if (editRaffle != null && isOwner) {
        var updatedRaffleName by remember(editRaffle) { mutableStateOf(editRaffle.name) }
        var twoFaCode by remember(editRaffle) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { ownerEditingRaffle = null },
            title = { Text("Modificar Rifa Oficial (Dueño 2FA)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Al renombrar '${editRaffle.name}', todos los Administradores, Vendedores y Puestos vinculados se sincronizarán automáticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = updatedRaffleName,
                        onValueChange = { updatedRaffleName = it },
                        label = { Text("Nuevo Nombre Oficial *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_raffle_name_input")
                    )
                    OutlinedTextField(
                        value = twoFaCode,
                        onValueChange = { twoFaCode = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Código 2FA Obligatorio del Dueño *") },
                        leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, tint = BurnishedGold) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_raffle_2fa_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = updatedRaffleName.trim().length >= 2 && twoFaCode.trim().length >= 4,
                    onClick = {
                        viewModel.updateRaffleNameByOwner(editRaffle, updatedRaffleName.trim(), twoFaCode.trim())
                        ownerEditingRaffle = null
                    },
                    modifier = Modifier.testTag("edit_raffle_confirm_btn")
                ) { Text("Guardar (2FA)") }
            },
            dismissButton = { TextButton(onClick = { ownerEditingRaffle = null }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Create User (Mandatory Extended Fields + Mutual Exclusivity + Official Raffle Assignment) ---
    if (showCreateUserDialog) {
        CreateUserDialog(
            actor = actor,
            availableAdmins = if (isExecutive) {
                uiState.users.filter { it.roleEnum == UserRole.ADMINISTRATOR && it.isActive }
            } else {
                listOf(actor)
            },
            raffleNames = uiState.raffleNames,
            onDismiss = { showCreateUserDialog = false },
            onSubmit = { u, fn, idNum, pw, role, ext, extName, quota, expPct, offline, comp, commPct, dw, s1, s2, s3, bonus, bio, adminId, raffleId ->
                viewModel.createUser(u, fn, idNum, pw, role, ext, extName, quota, expPct, offline, comp, commPct, dw, s1, s2, s3, bonus, bio, adminId, raffleId)
                showCreateUserDialog = false
            }
        )
    }

    // --- Dialog: Detailed User Profile Inspector (Creation Date, Personal Info, Time-Blocked Earnings) ---
    val inspUser = inspectingUser
    if (inspUser != null) {
        UserProfileDetailDialog(
            actor = actor,
            user = inspUser,
            allUsers = if (isExecutive) uiState.users else (uiState.scopedUsers + actor),
            allBooths = if (isExecutive) uiState.booths else uiState.scopedBooths,
            allTickets = if (isExecutive) uiState.tickets else uiState.scopedTickets,
            allDraws = if (isExecutive) uiState.draws else uiState.scopedDraws,
            onDismiss = { inspectingUser = null },
            onRequestOwnerEdit = { targetToEdit ->
                inspectingUser = null
                if (isOwner) {
                    ownerEditingUser = targetToEdit
                }
            }
        )
    }

    // --- Dialog: Owner-Exclusive User Modification (Mandatory 2FA + Mutual Exclusivity + Raffle) ---
    val editUserTarget = ownerEditingUser
    if (editUserTarget != null && isOwner) {
        OwnerEditUserDialog(
            target = editUserTarget,
            raffleNames = uiState.raffleNames,
            onDismiss = { ownerEditingUser = null },
            onSave = { fn, idNum, role, comp, commPct, s1, s2, s3, bonus, newPw, bio, assignedRaffleId, code2fa ->
                viewModel.updateUserByOwner(
                    target = editUserTarget,
                    fullName = fn,
                    idNumber = idNum,
                    role = role,
                    compensationType = comp,
                    commissionPct = commPct,
                    shift1Wage = s1,
                    shift2Wage = s2,
                    shift3Wage = s3,
                    goalBonusAmount = bonus,
                    newPassword = newPw,
                    facialBiometricEnabled = bio,
                    assignedRaffleId = assignedRaffleId,
                    twoFactorCode = code2fa
                )
                ownerEditingUser = null
            }
        )
    }

    // --- Dialog: Create or Edit Booth (Administrator-Exclusive + Separate Raffle Name & Booth Name) ---
    if (showCreateBoothDialog && isAdmin) {
        val currentBoothEdit = editingBooth
        val occupiedSellerIds = uiState.booths
            .filter { it.id != currentBoothEdit?.id && it.assignedSellerId.isNotBlank() }
            .map { it.assignedSellerId }
            .toSet()
        val eligibleUnassignedSellers = uiState.scopedUsers.filter { u ->
            val belongsToAdmin = u.administratorId == actor.id || u.createdByUserId == actor.id
            val isCurrentBoothSeller = currentBoothEdit != null && u.id == currentBoothEdit.assignedSellerId
            val isOccupiedElsewhere = u.id in occupiedSellerIds ||
                (u.assignedBoothId.isNotBlank() &&
                    u.assignedBoothId != currentBoothEdit?.id &&
                    uiState.booths.any { it.id == u.assignedBoothId })
            u.roleEnum.isStandardSeller &&
                (isCurrentBoothSeller || (u.isActive && belongsToAdmin && !isOccupiedElsewhere))
        }
        CreateBoothDialog(
            actor = actor,
            existingBooth = currentBoothEdit,
            raffleNames = uiState.raffleNames,
            sellers = eligibleUnassignedSellers,
            draws = uiState.scopedDraws,
            finishedDrawRecords = uiState.finishedDrawRecords,
            onDismiss = {
                showCreateBoothDialog = false
                editingBooth = null
            },
            onSubmit = { raffleId, name, loc, iconKey, logoUri, sellerId, limit, drawIds, drawCaps, capMode, regime, printOn ->
                if (currentBoothEdit == null) {
                    viewModel.createBooth(raffleId, name, loc, iconKey, logoUri, sellerId, limit, drawIds, drawCaps, capMode, regime, printOn)
                } else {
                    viewModel.updateBoothByAdmin(currentBoothEdit, raffleId, name, loc, iconKey, logoUri, sellerId, limit, drawIds, drawCaps, capMode, regime, printOn)
                }
                showCreateBoothDialog = false
                editingBooth = null
            }
        )
    }

    // --- Dialog: Add Temporary / Permanent Max Cap to Booth (Auto-updates system) ---
    val expBooth = expandingLimitBooth
    if (expBooth != null) {
        val liveBooth = uiState.scopedBooths.firstOrNull { it.id == expBooth.id } ?: expBooth
        val boothDraws = remember(liveBooth, uiState.scopedDraws) {
            val allowedIds = liveBooth.permittedDrawIds.toSet()
            val matching = if (allowedIds.isNotEmpty()) {
                uiState.scopedDraws.filter { it.id in allowedIds }
            } else {
                uiState.scopedDraws
            }
            matching.sortedWith(
                compareBy<DrawEntity>(
                    { d ->
                        val hm = RestrictedNumberValidator.parseCutoffHourMinute(d.cutoffTime)
                        if (hm != null) hm.first * 60 + hm.second else Int.MAX_VALUE
                    },
                    { it.name.lowercase() }
                )
            )
        }
        var applyToAllDraws by remember(liveBooth.id) { mutableStateOf(false) }
        var selectedDrawId by remember(liveBooth.id, boothDraws) {
            mutableStateOf(boothDraws.firstOrNull()?.id ?: "")
        }
        val selectedDraw = boothDraws.firstOrNull { it.id == selectedDrawId } ?: boothDraws.firstOrNull()
        val currentPrizeCapForDraw = selectedDraw?.let { liveBooth.localSalesCapForDraw(it.id) } ?: liveBooth.salesLimit

        // Default mode: "Agregar (+ C$)" so admin enters the extra amount and the system recalculates automatically
        var isAddMode by remember(liveBooth.id) { mutableStateOf(true) }
        var addedAmountTxt by remember(liveBooth.id) { mutableStateOf("") }
        var directCapTxt by remember(liveBooth.id, selectedDraw?.id, applyToAllDraws) {
            mutableStateOf(currentPrizeCapForDraw.toInt().toString())
        }
        var isTemp by remember(liveBooth.id) { mutableStateOf(true) }

        val parsedAddAmount = addedAmountTxt.toDoubleOrNull() ?: 0.0
        val parsedDirectCap = directCapTxt.toDoubleOrNull() ?: 0.0
        val targetDrawsPreview = remember(applyToAllDraws, boothDraws, selectedDraw) {
            if (applyToAllDraws) boothDraws else listOfNotNull(selectedDraw)
        }
        val isInputValid = targetDrawsPreview.isNotEmpty() &&
            if (isAddMode) parsedAddAmount > 0.0 else parsedDirectCap > 0.0

        val projectedPreview = remember(
            liveBooth, targetDrawsPreview, isAddMode, parsedAddAmount, parsedDirectCap, isTemp, isInputValid
        ) {
            if (!isInputValid) null
            else DynamicBoothCapCalculator.applyManualOrTemporaryCapAdjustment(
                booth = liveBooth,
                targetDraws = targetDrawsPreview,
                addedAmount = if (isAddMode) parsedAddAmount else null,
                directTargetCap = if (!isAddMode) parsedDirectCap else null,
                isTemporary = isTemp
            )
        }
        val exceedsGlobalRiskDraws = remember(projectedPreview, targetDrawsPreview) {
            val drawById = targetDrawsPreview.associateBy { it.id }
            projectedPreview?.drawAdjustments?.filter { item ->
                val d = drawById[item.drawId]
                d != null && item.newCap > d.maxTotalRiskCap + 0.01
            }.orEmpty()
        }
        val quickAddAmounts = remember { listOf(500, 1000, 2000, 5000, 10000) }

        AlertDialog(
            onDismissRequest = { expandingLimitBooth = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddCircleOutline,
                        contentDescription = null,
                        tint = ImperialTeal
                    )
                    Column {
                        Text(
                            text = "Agregar Tope Máximo Temporal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = liveBooth.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Mode toggle: Add Amount (+ C$) vs Set Direct Total
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = isAddMode,
                            onClick = { isAddMode = true },
                            label = { Text("Agregar (+ C$)") },
                            leadingIcon = if (isAddMode) {
                                { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expand_limit_mode_add_chip")
                        )
                        FilterChip(
                            selected = !isAddMode,
                            onClick = { isAddMode = false },
                            label = { Text("Definir Total") },
                            leadingIcon = if (!isAddMode) {
                                { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expand_limit_mode_direct_chip")
                        )
                    }

                    Text(
                        text = "Alcance del sorteo:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (boothDraws.isEmpty()) {
                        Text(
                            text = "Este puesto no tiene sorteos asignados disponibles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (boothDraws.size > 1) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (applyToAllDraws) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    border = BorderStroke(
                                        width = if (applyToAllDraws) 1.5.dp else 1.dp,
                                        color = if (applyToAllDraws) ImperialTeal else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { applyToAllDraws = true }
                                        .testTag("expand_limit_all_draws_option")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RadioButton(
                                            selected = applyToAllDraws,
                                            onClick = { applyToAllDraws = true }
                                        )
                                        Icon(
                                            imageVector = Icons.Default.SelectAll,
                                            contentDescription = null,
                                            tint = ImperialTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Todos los sorteos del puesto (${boothDraws.size})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (applyToAllDraws) FontWeight.Bold else FontWeight.Medium
                                            )
                                            Text(
                                                text = "Aplica la cantidad automáticamente a todos los sorteos activos",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            boothDraws.forEach { d ->
                                val isPicked = !applyToAllDraws && d.id == selectedDraw?.id
                                val dCap = liveBooth.localSalesCapForDraw(d.id)
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    border = BorderStroke(
                                        width = if (isPicked) 1.5.dp else 1.dp,
                                        color = if (isPicked) ImperialTeal else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            applyToAllDraws = false
                                            selectedDrawId = d.id
                                        }
                                        .testTag("expand_limit_draw_${d.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RadioButton(
                                            selected = isPicked,
                                            onClick = {
                                                applyToAllDraws = false
                                                selectedDrawId = d.id
                                            }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(d.colorHex))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${d.name} (${d.cutoffTime})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium
                                            )
                                            Text(
                                                text = "Tope actual: ${formatMoney(dCap)} • ${d.payoutMultiplier.toInt()}x",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (targetDrawsPreview.isNotEmpty()) {
                        if (isAddMode) {
                            OutlinedTextField(
                                value = addedAmountTxt,
                                onValueChange = { raw ->
                                    val filtered = raw.filter { c -> c.isDigit() || c == '.' }
                                    if (filtered.count { it == '.' } <= 1) {
                                        addedAmountTxt = filtered
                                    }
                                },
                                label = { Text("Cantidad a Agregar al Tope (C$) *") },
                                placeholder = { Text("Ej: 2000") },
                                prefix = {
                                    Text(
                                        text = "+ C$ ",
                                        fontWeight = FontWeight.Bold,
                                        color = ImperialTeal
                                    )
                                },
                                trailingIcon = {
                                    if (addedAmountTxt.isNotEmpty()) {
                                        IconButton(onClick = { addedAmountTxt = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Limpiar cantidad")
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("expand_limit_add_amount_input")
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(quickAddAmounts) { quickAmt ->
                                    AssistChip(
                                        onClick = {
                                            val next = (addedAmountTxt.toDoubleOrNull() ?: 0.0) + quickAmt
                                            addedAmountTxt = if (next % 1.0 == 0.0) next.toInt().toString() else "%.2f".format(next)
                                        },
                                        label = { Text("+C$ $quickAmt", fontWeight = FontWeight.SemiBold) },
                                        modifier = Modifier.testTag("expand_limit_quick_add_$quickAmt")
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = directCapTxt,
                                onValueChange = { raw ->
                                    val filtered = raw.filter { c -> c.isDigit() || c == '.' }
                                    if (filtered.count { it == '.' } <= 1) {
                                        directCapTxt = filtered
                                    }
                                },
                                label = { Text("Nuevo Tope Total de Premio por Número (C$) *") },
                                prefix = { Text("C$ ", fontWeight = FontWeight.Bold) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                isError = parsedDirectCap <= 0.0,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("expand_limit_prize_input")
                            )
                        }

                        // Live Automatic Calculation Summary Card
                        if (projectedPreview != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ImperialTeal.copy(alpha = 0.09f),
                                border = BorderStroke(1.2.dp, ImperialTeal.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("expand_limit_auto_preview")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Actualización Automática en el Sistema",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ImperialTeal
                                    )
                                    if (projectedPreview.drawAdjustments.size == 1) {
                                        val item = projectedPreview.drawAdjustments.first()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Tope actual (${item.drawName}):", style = MaterialTheme.typography.bodySmall)
                                            Text(formatMoney(item.previousCap), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        }
                                        if (isAddMode) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Cantidad a agregar:", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    "+ ${formatMoney(parsedAddAmount)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = RiskGreen
                                                )
                                            }
                                        }
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Nuevo tope automático:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                formatMoney(item.newCap),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = ImperialTeal
                                            )
                                        }
                                        Text(
                                            text = "Equivale a máx. ${formatMoney(item.equivalentMaxSalePerNumber)} en venta por número (${item.payoutMultiplier.toInt()}x).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        projectedPreview.drawAdjustments.forEach { item ->
                                            Text(
                                                text = "• ${item.drawName}: ${formatMoney(item.previousCap)} → ${formatMoney(item.newCap)} (máx. ${formatMoney(item.equivalentMaxSalePerNumber)}/Nº)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    if (projectedPreview.newSalesLimit > projectedPreview.previousSalesLimit + 0.009) {
                                        Text(
                                            text = "El límite por número/boleto subirá automáticamente de ${formatMoney(projectedPreview.previousSalesLimit)} a ${formatMoney(projectedPreview.newSalesLimit)} para permitir la venta inmediata.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ImperialTeal,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        if (exceedsGlobalRiskDraws.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = RiskAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Aviso: El nuevo tope local supera el límite global de riesgo configurado por el Dueño en ${exceedsGlobalRiskDraws.joinToString(", ") { it.drawName }}. El tope del puesto se guardará, pero las ventas globales respetarán el tope del sorteo.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskAmber,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isTemp,
                            onClick = { isTemp = true },
                            label = { Text("Temporal (Solo Sorteo)") },
                            modifier = Modifier.testTag("expand_limit_temp_chip")
                        )
                        FilterChip(
                            selected = !isTemp,
                            onClick = { isTemp = false },
                            label = { Text("Permanente") },
                            modifier = Modifier.testTag("expand_limit_perm_chip")
                        )
                    }
                    Text(
                        text = if (isTemp) {
                            "Se aplica de inmediato en POS y validaciones de venta; si el puesto es Dinámico, se restablecerá automáticamente en la siguiente jornada."
                        } else {
                            "Actualiza de forma permanente el tope del puesto en todo el sistema."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = isInputValid,
                    onClick = {
                        if (isInputValid) {
                            val drawForCall = selectedDraw ?: boothDraws.first()
                            viewModel.expandBoothLimit(
                                booth = liveBooth,
                                drawId = drawForCall.id,
                                drawName = if (applyToAllDraws) "Todos los sorteos" else drawForCall.name,
                                newMaxPrizePerNumber = if (isAddMode) {
                                    projectedPreview?.drawAdjustments?.firstOrNull()?.newCap ?: parsedAddAmount
                                } else {
                                    parsedDirectCap
                                },
                                isTemporary = isTemp,
                                addedAmount = if (isAddMode) parsedAddAmount else null,
                                applyToAllDraws = applyToAllDraws
                            )
                            expandingLimitBooth = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_expand_limit_btn")
                ) {
                    Text(if (isAddMode) "Agregar y Aplicar" else "Aplicar Tope")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { expandingLimitBooth = null },
                    modifier = Modifier.testTag("cancel_expand_limit_btn")
                ) { Text("Cancelar") }
            }
        )
    }

    // --- Dialog: Create Promotion ---
    if (showCreatePromoDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var boothId by remember { mutableStateOf(uiState.scopedBooths.firstOrNull()?.id ?: "") }
        AlertDialog(
            onDismissRequest = { showCreatePromoDialog = false },
            title = { Text("Asignar Promoción a Puesto") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título Promoción") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Texto en Boleto") })
                    Text("Puesto destino:", style = MaterialTheme.typography.labelLarge)
                    uiState.scopedBooths.forEach { b ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { boothId = b.id }
                        ) {
                            RadioButton(selected = boothId == b.id, onClick = { boothId = b.id })
                            Text(b.name)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank() && boothId.isNotBlank()) {
                        viewModel.createPromotion(title, desc, boothId)
                        showCreatePromoDialog = false
                    }
                }) { Text("Asignar") }
            },
            dismissButton = { TextButton(onClick = { showCreatePromoDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Create or Edit Daily Draw (Unique Name & Color, Max Total Risk Limit ONLY, No Per-Number Cap) ---
    if (showCreateDrawDialog) {
        val currentEdit = if (actor.roleEnum == UserRole.MANAGEMENT) null else editingDraw
        val currentEditTodayEntry = currentEdit?.let { edit ->
            uiState.scopedDailyDrawRegistry.firstOrNull {
                it.drawId == edit.id && it.drawDateKey == todayDateKey
            }
        }
        val isEditAllowedNow = currentEdit == null ||
            (isOwner && DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                draw = currentEdit,
                serverNowMillis = clockTick,
                targetDateKey = todayDateKey,
                todayRegistryEntry = currentEditTodayEntry
            )) ||
            (isAdmin && actor.isExternalRental)
        val otherDraws = uiState.scopedDraws.filter { it.id != currentEdit?.id }
        val usedColors = otherDraws.map { it.colorHex }.toSet()
        val palette = listOf(
            0xFF0F6B7A, 0xFFC9962B, 0xFF6B3FA0, 0xFF0F9D68, 0xFFD62839, 0xFF1E6CE0,
            0xFFD96B27, 0xFF00838F, 0xFFAD1457, 0xFF2E7D32, 0xFF455A64, 0xFF5D4037
        )
        val initialColor = currentEdit?.colorHex ?: palette.firstOrNull { it !in usedColors } ?: palette.first()

        var dName by remember(currentEdit) { mutableStateOf(currentEdit?.name ?: "") }
        var dCutoff by remember(currentEdit) {
            mutableStateOf(
                currentEdit?.cutoffTime ?: DailyDrawRegistryBuilder.defaultActiveCutoffTime(
                    serverNowMillis = clockTick,
                    usedCutoffs = otherDraws.map { it.cutoffTime }.toSet()
                )
            )
        }
        var dMult by remember(currentEdit) { mutableStateOf((currentEdit?.payoutMultiplier ?: 80.0).toInt().toString()) }
        var dMaxRisk by remember(currentEdit) { mutableStateOf((currentEdit?.maxTotalRiskCap ?: 20000.0).toInt().toString()) }
        var pickedColor by remember(currentEdit) { mutableLongStateOf(initialColor) }

        val isDuplicateName = dName.trim().isNotBlank() &&
            otherDraws.any { it.name.trim().equals(dName.trim(), ignoreCase = true) }
        val normalizedCutoff = DailyDrawRegistryBuilder.normalizeCutoffTime(dCutoff)
        val conflictingCutoffDraw = normalizedCutoff?.let {
            DailyDrawRegistryBuilder.findDrawWithSameCutoffTime(it, otherDraws)
        }
        val isDuplicateCutoff = conflictingCutoffDraw != null
        val isInvalidCutoffFormat = dCutoff.isNotBlank() && normalizedCutoff == null
        val isDuplicateColor = pickedColor in usedColors

        AlertDialog(
            onDismissRequest = {
                showCreateDrawDialog = false
                editingDraw = null
            },
            title = { Text(if (currentEdit == null) "Nuevo Sorteo Diario" else "Editar Sorteo • ${currentEdit.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentEdit == null) {
                        Surface(
                            color = InfoBlue.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = InfoBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Estado inicial: ACTIVO (permanece Activo mientras no esté Finalizado ni Declarado).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InfoBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (!isEditAllowedNow) {
                        Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Regla general: Solo el Dueño puede modificar la información o el límite de riesgo/pérdida mientras el sorteo esté ACTIVO en la fecha actual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = dName,
                        onValueChange = { dName = it },
                        label = { Text("Nombre Único e Irrepetible *") },
                        enabled = isEditAllowedNow,
                        isError = isDuplicateName,
                        supportingText = if (isDuplicateName) {
                            { Text("Este nombre ya está asignado a otro sorteo.", color = RiskRed) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("draw_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dCutoff,
                            onValueChange = { dCutoff = it.filter { c -> c.isDigit() || c == ':' }.take(5) },
                            label = { Text("Hora Cierre (HH:mm)") },
                            enabled = isEditAllowedNow,
                            isError = isDuplicateCutoff || isInvalidCutoffFormat,
                            supportingText = when {
                                conflictingCutoffDraw != null -> {
                                    { Text("Ya declarada en '${conflictingCutoffDraw.name}'.", color = RiskRed) }
                                }
                                isInvalidCutoffFormat -> {
                                    { Text("Formato HH:mm inválido.", color = RiskRed) }
                                }
                                else -> null
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("draw_cutoff_input")
                        )
                        OutlinedTextField(
                            value = dMult,
                            onValueChange = { dMult = it.filter { c -> c.isDigit() } },
                            label = { Text("Premio Equivalente (x)") },
                            enabled = isEditAllowedNow,
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("draw_multiplier_input")
                        )
                    }
                    if (conflictingCutoffDraw != null) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("draw_duplicate_cutoff_error")
                        ) {
                            Text(
                                text = "Normativa: No se puede crear el sorteo porque la hora de finalización ($normalizedCutoff) ya existe declarada en '${conflictingCutoffDraw.name}'.",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskRed,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    val parsedMult = (dMult.toDoubleOrNull() ?: 80.0).coerceAtLeast(1.0)
                    val parsedMaxRisk = (dMaxRisk.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    val equivMaxSalePerNum = if (parsedMaxRisk > 0.0) parsedMaxRisk / parsedMult else 0.0
                    OutlinedTextField(
                        value = dMaxRisk,
                        onValueChange = { dMaxRisk = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Límite Máx. Riesgo / Pérdida por Sorteo Diario (C$) *") },
                        enabled = isEditAllowedNow,
                        supportingText = {
                            Text(
                                "Valor total de pérdida máxima por sorteo diario en todo el sistema. Equivale al premio equivalente máximo por cada número (00–99), no al total de venta. Con premio equivalente ${parsedMult.toInt()}x = máx. ${formatMoney(equivMaxSalePerNum)} vendidos por número."
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("draw_max_risk_input")
                    )

                    Text("Color Visual Único del Sorteo (no repetible):", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.chunked(6).forEach { rowColors ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowColors.forEach { hex ->
                                    val isUsed = hex in usedColors
                                    val isSelected = pickedColor == hex
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex).copy(alpha = if (isUsed) 0.28f else 1f))
                                            .clickable(enabled = !isUsed && isEditAllowedNow) { pickedColor = hex }
                                            .testTag("draw_color_${hex.toString(16)}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected && !isUsed) {
                                            Icon(Icons.Default.Check, contentDescription = "Color seleccionado", tint = Color.White, modifier = Modifier.size(18.dp))
                                        } else if (isUsed) {
                                            Icon(Icons.Default.Lock, contentDescription = "Color en uso", tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (isDuplicateColor) {
                        Text(
                            text = "Seleccione un color disponible (los colores con candado ya pertenecen a otro sorteo).",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskRed
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    FilledTonalButton(
                        onClick = { showDrawChangeHistoryDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("view_draw_change_history_dialog_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Ver Registro de Sorteos (${uiState.scopedDrawChangeHistory.size})")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = isEditAllowedNow &&
                        dName.trim().isNotBlank() &&
                        !isDuplicateName &&
                        !isDuplicateColor &&
                        !isDuplicateCutoff &&
                        normalizedCutoff != null,
                    onClick = {
                        viewModel.saveDraw(
                            existingId = currentEdit?.id,
                            name = dName,
                            colorHex = pickedColor,
                            cutoffTime = normalizedCutoff ?: dCutoff,
                            payoutMultiplier = dMult.toDoubleOrNull() ?: 80.0,
                            maxTotalRiskCap = dMaxRisk.toDoubleOrNull() ?: 20000.0
                        )
                        showCreateDrawDialog = false
                        editingDraw = null
                    },
                    modifier = Modifier.testTag("save_draw_confirm_btn")
                ) { Text(if (currentEdit == null) "Crear Sorteo" else "Guardar Cambios") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDrawDialog = false
                    editingDraw = null
                }) { Text("Cancelar") }
            }
        )
    }

    // --- Dialog: Confirm Delete Draw (Owner-Exclusive + Zero-Sales Rule) ---
    val delDraw = deletingDraw
    if (delDraw != null && isOwner) {
        val deletionCheck = remember(delDraw.id, uiState.tickets, uiState.finishedDrawRecords, uiState.users) {
            DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
                drawId = delDraw.id,
                allTickets = uiState.tickets,
                allFinishedRecords = uiState.finishedDrawRecords,
                allUsers = uiState.users
            )
        }
        AlertDialog(
            onDismissRequest = { deletingDraw = null },
            title = { Text("Eliminar Sorteo • ${delDraw.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!deletionCheck.canDelete) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_draw_blocked_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Block,
                                    contentDescription = "Eliminación denegada",
                                    tint = RiskRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Eliminación denegada: se encontraron ${deletionCheck.buildDenialSummaryEs()} asignados al sorteo '${delDraw.name}'. No es posible eliminar un sorteo con ventas registradas.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RiskRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No se encontraron ventas asignadas al sorteo '${delDraw.name}' (cierre ${delDraw.cutoffTime}) en vendedores ni rotadores internos o externos. ¿Confirma eliminarlo? Esta acción quedará registrada en la bitácora de auditoría.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                if (deletionCheck.canDelete) {
                    Button(
                        onClick = {
                            viewModel.deleteDraw(delDraw)
                            deletingDraw = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                        modifier = Modifier.testTag("confirm_delete_draw_btn")
                    ) { Text("Eliminar") }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingDraw = null },
                    modifier = Modifier.testTag("cancel_delete_draw_btn")
                ) {
                    Text(if (deletionCheck.canDelete) "Cancelar" else "Entendido")
                }
            }
        )
    }

    // --- Dialog: Full Log of Created & Modified Draws ---
    if (showDrawChangeHistoryDialog) {
        DrawChangeHistoryDialog(
            entries = uiState.scopedDrawChangeHistory,
            onDismiss = { showDrawChangeHistoryDialog = false }
        )
    }

    // --- Dialog: Full Log of Created & Modified Booths ("Puestos") ---
    if (showBoothChangeHistoryDialog) {
        BoothChangeHistoryDialog(
            entries = uiState.scopedBoothChangeHistory,
            onDismiss = { showBoothChangeHistoryDialog = false }
        )
    }

    // --- Dialog: Declare Winning Number (Strict Post-Cutoff Only) ---
    val winDraw = declaringWinnerDraw
    if (winDraw != null) {
        var winNum by remember { mutableStateOf("") }
        val stillOpen = RestrictedNumberValidator.isDrawSellingOpen(winDraw, clockTick)
        AlertDialog(
            onDismissRequest = { declaringWinnerDraw = null },
            title = { Text("Declarar Ganador • ${winDraw.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (stillOpen) {
                        Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "BLOQUEADO: El sorteo sigue activo antes de su hora límite (${winDraw.cutoffTime}). Solo podrá declarar el ganador cuando haya pasado la hora de cierre.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Text(
                            when {
                                isExecutive && winDraw.tenantId == com.example.security.SecurityConstants.TENANT_INTERNAL ->
                                    "Al declarar el ganador oficial post-corte (${winDraw.cutoffTime}), se actualizarán automáticamente todos los registros de vendedores internos de este sorteo en la fecha actual con el número ganador y el Premio (venta del número en la matriz × ${winDraw.payoutMultiplier.toInt()}x)."
                                isAdmin && actor.isExternalRental ->
                                    "Al declarar el ganador oficial post-corte (${winDraw.cutoffTime}), se actualizarán automáticamente todos los registros de tus vendedores externos en este sorteo para la fecha actual con el número ganador y el Premio (venta del número en su matriz × ${winDraw.payoutMultiplier.toInt()}x)."
                                else ->
                                    "Al declarar el ganador oficial post-corte (${winDraw.cutoffTime}), se actualizarán los registros del sorteo de hoy con el número ganador y el Premio (${winDraw.payoutMultiplier.toInt()}x), pasando las ventas a Cuentas por Cobrar."
                            }
                        )
                    }
                    OutlinedTextField(
                        value = winNum,
                        onValueChange = { winNum = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Número Ganador Oficial (00–99)") },
                        enabled = !stillOpen,
                        singleLine = true,
                        modifier = Modifier.testTag("winning_number_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !stillOpen && winNum.isNotBlank(),
                    onClick = {
                        viewModel.declareWinningNumber(winDraw, winNum)
                        declaringWinnerDraw = null
                    },
                    modifier = Modifier.testTag("confirm_declare_winner_btn")
                ) { Text("Declarar Oficial") }
            },
            dismissButton = { TextButton(onClick = { declaringWinnerDraw = null }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Edit Admin Quota & Deductible Operational Expense % ---
    val editAdm = editingAdminQuota
    if (editAdm != null) {
        var qTxt by remember(editAdm) { mutableStateOf(editAdm.maxBoothQuota.toString()) }
        var pctTxt by remember(editAdm) { mutableStateOf(editAdm.operationalExpensePct.toString()) }
        AlertDialog(
            onDismissRequest = { editingAdminQuota = null },
            title = { Text("Cuota y Gastos • ${editAdm.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = qTxt, onValueChange = { qTxt = it.filter { c -> c.isDigit() } }, label = { Text("Máx. Puestos y Vendedores (1:1)") }, singleLine = true)
                    OutlinedTextField(value = pctTxt, onValueChange = { pctTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("% Deducible Gastos Operativos") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateAdminQuota(editAdm, qTxt.toIntOrNull() ?: editAdm.maxBoothQuota, pctTxt.toDoubleOrNull() ?: editAdm.operationalExpensePct)
                    editingAdminQuota = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { editingAdminQuota = null }) { Text("Cancelar") } }
        )
    }

    // --- Owner 2FA Permanent User Deletion ---
    val delTarget = pendingOwner2FaDeleteUser
    if (delTarget != null) {
        OwnerTwoFactorDialog(
            title = "Eliminar Usuario Permanentemente",
            description = "Eliminación definitiva de ${delTarget.fullName} (@${delTarget.username}). Acción exclusiva del Dueño con 2FA obligatorio.",
            onDismiss = { pendingOwner2FaDeleteUser = null },
            onAuthorized = { code ->
                viewModel.deleteUserByOwner(delTarget, code)
                pendingOwner2FaDeleteUser = null
            }
        )
    }

    // --- Owner 2FA Offline User Status Toggle ---
    val offTarget = pendingOwner2FaOfflineToggle
    if (offTarget != null) {
        OwnerTwoFactorDialog(
            title = "Estado Offline (Activo/Inactivo)",
            description = "Cambiar acceso local offline de ${offTarget.first.fullName} a ${if (offTarget.second) "ACTIVO" else "INACTIVO"}.",
            onDismiss = { pendingOwner2FaOfflineToggle = null },
            onAuthorized = { code ->
                viewModel.toggleOfflineUserByOwner(offTarget.first, offTarget.second, code)
                pendingOwner2FaOfflineToggle = null
            }
        )
    }

    // --- Per-Booth Immutable Chronological Audit History Dialog ---
    val historyBooth = inspectingBoothHistory
    if (historyBooth != null) {
        BoothMovementAuditDialog(
            booth = historyBooth,
            auditLogs = if (isExecutive) uiState.auditLogs else uiState.scopedAuditLogs,
            viewModel = viewModel,
            onDismiss = { inspectingBoothHistory = null }
        )
    }
}

@Composable
private fun CreateUserDialog(
    actor: UserEntity,
    availableAdmins: List<UserEntity>,
    raffleNames: List<RaffleNameEntity>,
    onDismiss: () -> Unit,
    onSubmit: (
        username: String, fullName: String, idNumber: String, password: String, role: UserRole,
        isExternal: Boolean, extName: String, quota: Int, expPct: Double,
        isOffline: Boolean, comp: CompensationType, commPct: Double,
        dailyWage: Double, s1: Double, s2: Double, s3: Double, bonus: Double, bio: Boolean,
        assignedAdminId: String, assignedRaffleId: String
    ) -> Unit
) {
    val allowedRoles = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
        listOf(UserRole.SELLER, UserRole.ROTATOR)
    } else {
        listOf(UserRole.MANAGEMENT, UserRole.ADMINISTRATOR, UserRole.CASHIER, UserRole.HR, UserRole.SELLER, UserRole.ROTATOR)
    }
    var selectedRole by remember { mutableStateOf(allowedRoles.first()) }
    var username by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isExternal by remember { mutableStateOf(false) }
    var extName by remember { mutableStateOf("") }
    var quotaTxt by remember { mutableStateOf("5") }
    var expPctTxt by remember { mutableStateOf("3.5") }
    var isOffline by remember { mutableStateOf(false) }

    // Mutually Exclusive Compensation Fields
    var compType by remember { mutableStateOf(CompensationType.PERCENTAGE) }
    var commPctTxt by remember { mutableStateOf("10") }
    var s1Txt by remember { mutableStateOf("") }
    var s2Txt by remember { mutableStateOf("") }
    var s3Txt by remember { mutableStateOf("") }
    var bonusTxt by remember { mutableStateOf("") }

    var facialBio by remember { mutableStateOf(false) }
    var assignedAdminId by remember {
        mutableStateOf(
            if (actor.roleEnum == UserRole.ADMINISTRATOR) actor.id
            else availableAdmins.firstOrNull()?.id ?: ""
        )
    }
    var selectedRaffleId by remember(raffleNames) {
        mutableStateOf(raffleNames.firstOrNull()?.id ?: "")
    }

    fun selectCompensationType(next: CompensationType) {
        compType = next
        if (next == CompensationType.FIXED) {
            commPctTxt = ""
            if (s1Txt.isBlank() && s2Txt.isBlank() && s3Txt.isBlank()) {
                s1Txt = "12"
                s2Txt = "12"
                s3Txt = "16"
                bonusTxt = "25"
            }
        } else {
            s1Txt = ""
            s2Txt = ""
            s3Txt = ""
            bonusTxt = ""
            if (commPctTxt.isBlank()) commPctTxt = "10"
        }
    }

    val creationPreviewDate = remember { formatTimestampEs(System.currentTimeMillis()) }
    val selectedAdminEntity = remember(assignedAdminId, availableAdmins) {
        availableAdmins.firstOrNull { it.id == assignedAdminId }
    }
    val previewExternal = when {
        actor.roleEnum == UserRole.ADMINISTRATOR -> actor.isExternalRental
        selectedRole == UserRole.ADMINISTRATOR && actor.roleEnum.isExecutive -> isExternal
        selectedRole.isStandardSeller && selectedAdminEntity != null -> selectedAdminEntity.isExternalRental
        else -> false
    }
    val previewExtCompany = when {
        actor.roleEnum == UserRole.ADMINISTRATOR -> actor.externalCompanyName
        selectedRole == UserRole.ADMINISTRATOR && isExternal -> extName
        selectedRole.isStandardSeller && selectedAdminEntity != null -> selectedAdminEntity.externalCompanyName
        else -> ""
    }
    val previewInheritedRaffle = when {
        actor.roleEnum == UserRole.ADMINISTRATOR -> actor.assignedRaffleName
        selectedRole.isStandardSeller && selectedAdminEntity != null -> selectedAdminEntity.assignedRaffleName
        else -> ""
    }

    val isPctActive = compType == CompensationType.PERCENTAGE
    val isFixedActive = compType == CompensationType.FIXED
    val parsedComm = commPctTxt.toDoubleOrNull() ?: 0.0
    val parsedFixedSum = (s1Txt.toDoubleOrNull() ?: 0.0) + (s2Txt.toDoubleOrNull() ?: 0.0) + (s3Txt.toDoubleOrNull() ?: 0.0)
    val isCompValid = if (isPctActive) (parsedComm > 0.0 && parsedComm <= 50.0) else (parsedFixedSum > 0.0)
    val isRaffleValid = selectedRole != UserRole.ADMINISTRATOR || selectedRaffleId.isNotBlank()

    val isFormValid = fullName.trim().length >= 2 &&
        idNumber.trim().length >= 4 &&
        username.trim().length >= 3 &&
        password.length >= 6 &&
        isCompValid &&
        isRaffleValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Crear Cuenta de Usuario", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClassificationBadge(isExternal = previewExternal, companyName = previewExtCompany)
                    Text(
                        "Alta: $creationPreviewDate",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("1. Rol del Usuario *:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allowedRoles) { r ->
                        FilterChip(
                            selected = selectedRole == r,
                            onClick = {
                                selectedRole = r
                                if (!r.isStandardSeller) isOffline = false
                            },
                            label = { Text(r.labelEs) }
                        )
                    }
                }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("2. Nombre Completo *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_fullname_input")
                )
                OutlinedTextField(
                    value = idNumber,
                    onValueChange = { idNumber = it },
                    label = { Text("3. Número de Cédula / Identificación *") },
                    leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_id_number_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("4. Usuario (mín. 3) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_username_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("5. Contraseña (mín. 6, Hash+Salt) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_password_input")
                )

                Text("6. Tipo de Pago Obligatorio (Mutuamente Excluyente) *:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompensationType.entries.forEach { ct ->
                        FilterChip(
                            selected = compType == ct,
                            onClick = { selectCompensationType(ct) },
                            label = { Text(ct.labelEs) },
                            modifier = Modifier.testTag("create_user_comp_${ct.name.lowercase()}")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = commPctTxt,
                        onValueChange = { commPctTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        enabled = isPctActive,
                        label = { Text("Comisión %") },
                        supportingText = { Text(if (isPctActive) "Obligatorio (> 0%)" else "Deshabilitado (Fijo)") },
                        modifier = Modifier.weight(1f).testTag("create_user_commission_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bonusTxt,
                        onValueChange = { bonusTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        enabled = isFixedActive,
                        label = { Text("Bono Meta (C$)") },
                        supportingText = { Text(if (isFixedActive) "Opcional C$" else "Deshabilitado (%)") },
                        modifier = Modifier.weight(1f).testTag("create_user_bonus_input"),
                        singleLine = true
                    )
                }
                Text(
                    text = if (isFixedActive) "Salario Fijo / Jornada por Sorteo (C$) *:" else "Salario Fijo por Sorteo (Bloqueado por Comisión %):",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isFixedActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = s1Txt, onValueChange = { s1Txt = it.filter { c -> c.isDigit() || c == '.' } }, enabled = isFixedActive, label = { Text("S1") }, modifier = Modifier.weight(1f).testTag("create_user_s1_input"), singleLine = true)
                    OutlinedTextField(value = s2Txt, onValueChange = { s2Txt = it.filter { c -> c.isDigit() || c == '.' } }, enabled = isFixedActive, label = { Text("S2") }, modifier = Modifier.weight(1f).testTag("create_user_s2_input"), singleLine = true)
                    OutlinedTextField(value = s3Txt, onValueChange = { s3Txt = it.filter { c -> c.isDigit() || c == '.' } }, enabled = isFixedActive, label = { Text("S3") }, modifier = Modifier.weight(1f).testTag("create_user_s3_input"), singleLine = true)
                }

                if (selectedRole == UserRole.ADMINISTRATOR && actor.roleEnum.isExecutive) {
                    HorizontalDivider()
                    Text("7. Nombre de Rifa Oficial Asignado (Obligatorio) *:", style = MaterialTheme.typography.labelLarge)
                    if (raffleNames.isEmpty()) {
                        Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Debe agregar al menos un Nombre de Rifa oficial en la pestaña 'Rifas' antes de crear un Administrador.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(raffleNames, key = { it.id }) { rf ->
                                FilterChip(
                                    selected = selectedRaffleId == rf.id,
                                    onClick = { selectedRaffleId = rf.id },
                                    label = { Text(rf.name) },
                                    modifier = Modifier.testTag("create_admin_raffle_${rf.id}")
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Administrador Externo (Renta SaaS)", style = MaterialTheme.typography.titleSmall)
                            Text("Externos gestionan sus propios sorteos; Internos no acceden al Panel de Sorteos", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = isExternal, onCheckedChange = { isExternal = it }, modifier = Modifier.testTag("create_admin_external_switch"))
                    }
                    if (isExternal) {
                        OutlinedTextField(value = extName, onValueChange = { extName = it }, label = { Text("Nombre Empresa Cliente SaaS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = quotaTxt, onValueChange = { quotaTxt = it.filter { c -> c.isDigit() } }, label = { Text("Cuota Puestos 1:1") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = expPctTxt, onValueChange = { expPctTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("% Gastos Op.") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                }

                // Offline mode is strictly exclusive to Sellers & Rotators/Substitutes
                if (selectedRole.isStandardSeller) {
                    if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Herencia automática: ID Admin ${actor.id.take(8).uppercase()} • Clasificación ${if (actor.isExternalRental) "EXTERNO / RENTA" else "INTERNO"}${if (previewInheritedRaffle.isNotBlank()) " • Rifa: $previewInheritedRaffle" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else if (actor.roleEnum.isExecutive && availableAdmins.isNotEmpty()) {
                        Text("Administrador Responsable (hereda Rifa e Interno/Externo):", style = MaterialTheme.typography.labelMedium)
                        availableAdmins.forEach { adm ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().clickable { assignedAdminId = adm.id }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    RadioButton(selected = assignedAdminId == adm.id, onClick = { assignedAdminId = adm.id })
                                    Column {
                                        Text("${adm.fullName} (ID: ${adm.id.take(8).uppercase()})", style = MaterialTheme.typography.bodySmall)
                                        if (adm.assignedRaffleName.isNotBlank()) {
                                            Text("Rifa: ${adm.assignedRaffleName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                ClassificationBadge(isExternal = adm.isExternalRental)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Modo Exclusivamente Offline", style = MaterialTheme.typography.titleSmall)
                            Text("Solo Vendedores/Rotadores • Vinculado a 1 dispositivo", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = isOffline,
                            onCheckedChange = { isOffline = it },
                            modifier = Modifier.testTag("create_user_offline_switch")
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Habilitar Biometría Facial", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = facialBio, onCheckedChange = { facialBio = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isFormValid,
                onClick = {
                    val s1 = if (isFixedActive) (s1Txt.toDoubleOrNull() ?: 0.0) else 0.0
                    val s2 = if (isFixedActive) (s2Txt.toDoubleOrNull() ?: 0.0) else 0.0
                    val s3 = if (isFixedActive) (s3Txt.toDoubleOrNull() ?: 0.0) else 0.0
                    val bonusVal = if (isFixedActive) (bonusTxt.toDoubleOrNull() ?: 0.0) else 0.0
                    val commVal = if (isPctActive) (commPctTxt.toDoubleOrNull() ?: 0.0) else 0.0
                    val effectiveOffline = isOffline && selectedRole.isStandardSeller
                    val effectiveAdminId = if (actor.roleEnum == UserRole.ADMINISTRATOR) actor.id else assignedAdminId
                    val effectiveRaffleId = if (selectedRole == UserRole.ADMINISTRATOR) selectedRaffleId else ""
                    onSubmit(
                        username, fullName.trim(), idNumber.trim(), password, selectedRole,
                        isExternal, extName, quotaTxt.toIntOrNull() ?: 5, expPctTxt.toDoubleOrNull() ?: 3.0,
                        effectiveOffline, compType, commVal,
                        s1 + s2 + s3, s1, s2, s3, bonusVal, facialBio,
                        effectiveAdminId, effectiveRaffleId
                    )
                },
                modifier = Modifier.testTag("create_user_confirm_btn")
            ) { Text("Crear Cuenta") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun CreateBoothDialog(
    actor: UserEntity,
    existingBooth: BoothEntity?,
    raffleNames: List<RaffleNameEntity>,
    sellers: List<UserEntity>,
    draws: List<DrawEntity>,
    finishedDrawRecords: List<FinishedDrawRecordEntity>,
    onDismiss: () -> Unit,
    onSubmit: (
        raffleId: String, name: String, location: String, receiptIconKey: String, customLogoUri: String,
        sellerId: String, limit: Double, drawIds: List<String>, drawSalesLimits: Map<String, Double>,
        capMode: CapMode, regime: SalesRegime, printOn: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val validDrawIds = remember(draws) { draws.map { it.id }.toSet() }
    val resolvedInitialRaffleId = remember(existingBooth, raffleNames, actor.assignedRaffleId) {
        listOf(
            existingBooth?.raffleId.orEmpty(),
            actor.assignedRaffleId,
            raffleNames.firstOrNull { it.name.equals(existingBooth?.raffleName, ignoreCase = true) }?.id.orEmpty(),
            raffleNames.firstOrNull()?.id.orEmpty()
        ).firstOrNull { candidate ->
            candidate.isNotBlank() && (raffleNames.isEmpty() || raffleNames.any { it.id == candidate })
        } ?: raffleNames.firstOrNull()?.id.orEmpty()
    }
    var selectedRaffleId by remember(existingBooth, raffleNames) {
        mutableStateOf(resolvedInitialRaffleId)
    }
    var name by remember(existingBooth) { mutableStateOf(existingBooth?.name ?: "") }
    var location by remember(existingBooth) { mutableStateOf(existingBooth?.location ?: "") }
    var customLogoUri by remember(existingBooth) { mutableStateOf(existingBooth?.customLogoUri ?: "") }
    var logoPickError by remember(existingBooth) { mutableStateOf<String?>(null) }
    var sellerId by remember(existingBooth, sellers) {
        val preferred = existingBooth?.assignedSellerId?.takeIf { id -> sellers.any { it.id == id } }
            ?: sellers.firstOrNull()?.id
            ?: ""
        mutableStateOf(preferred)
    }
    var limitTxt by remember(existingBooth) { mutableStateOf((existingBooth?.salesLimit ?: 500.0).toInt().toString()) }
    var selectedDrawIds by remember(existingBooth, validDrawIds) {
        val existingValid = existingBooth?.permittedDrawIds
            ?.filter { it in validDrawIds }
            ?.toSet()
            .orEmpty()
        mutableStateOf(if (existingValid.isNotEmpty()) existingValid else validDrawIds)
    }
    var drawCapsText by remember(existingBooth, draws) {
        val existingMap = existingBooth?.drawSalesLimitsMap.orEmpty()
        mutableStateOf(
            draws.associate { d ->
                val initialCap = existingMap[d.id]
                    ?: d.maxTotalRiskCap.takeIf { it > 0.0 }
                    ?: 16000.0
                d.id to initialCap.toInt().toString()
            }
        )
    }
    var capMode by remember(existingBooth) { mutableStateOf(existingBooth?.capModeEnum ?: CapMode.DYNAMIC) }
    var regime by remember(existingBooth) { mutableStateOf(existingBooth?.salesRegimeEnum ?: SalesRegime.CONDITIONAL) }
    var printOn by remember(existingBooth) { mutableStateOf(existingBooth?.physicalPrintEnabled ?: true) }

    val dynamicEvaluations = remember(existingBooth?.id, draws, finishedDrawRecords) {
        val targetBoothId = existingBooth?.id.orEmpty()
        draws.associate { d ->
            d.id to DynamicBoothCapCalculator.evaluateDrawForBooth(
                boothId = targetBoothId,
                draw = d,
                finishedRecords = if (targetBoothId.isNotBlank()) finishedDrawRecords else emptyList()
            )
        }
    }

    // Play-Policy Compliant Zero-Permission Android Photo Picker -> Encoded & Persisted Directly in Room DB
    val boothLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            ReceiptImageHelper.persistPickedLogoForDatabase(context, uri)
                .onSuccess { encodedLogoData ->
                    customLogoUri = encodedLogoData
                    logoPickError = null
                }
                .onFailure { err ->
                    logoPickError = err.message ?: "No se pudo guardar el logo seleccionado en la base de datos."
                }
        }
    }

    val activeSelectedDrawIds = selectedDrawIds.filter { it in validDrawIds }.toSet()
    val parsedLimit = limitTxt.toDoubleOrNull() ?: 0.0
    val parsedSelectedDrawCaps = activeSelectedDrawIds.associateWith { id ->
        if (capMode == CapMode.DYNAMIC) {
            dynamicEvaluations[id]?.adjustedDynamicCap ?: DynamicBoothCapCalculator.MIN_DYNAMIC_CAP
        } else {
            drawCapsText[id]?.toDoubleOrNull() ?: 0.0
        }
    }
    val allSelectedDrawCapsValid = activeSelectedDrawIds.isNotEmpty() &&
        parsedSelectedDrawCaps.values.all { it > 0.0 }
    val validationHint = when {
        selectedRaffleId.isBlank() -> "Seleccione un Nombre de Rifa oficial."
        name.trim().isBlank() -> "Ingrese el Nombre del Puesto."
        parsedLimit <= 0.0 -> "Ingrese un límite por número mayor a 0."
        sellerId.isBlank() || sellers.none { it.id == sellerId } -> "Seleccione un Vendedor o Rotador disponible."
        activeSelectedDrawIds.isEmpty() -> "Seleccione al menos un sorteo permitido."
        !allSelectedDrawCapsValid -> "Defina un tope de premio local mayor a 0 para cada sorteo seleccionado."
        else -> null
    }
    val isFormValid = validationHint == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (existingBooth == null) "Crear Puesto de Venta" else "Gestionar Puesto • ${existingBooth.name}")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Clasificación heredada:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ClassificationBadge(isExternal = actor.isExternalRental, companyName = actor.externalCompanyName)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Separate Field 1: Pre-configured Official Raffle Name Selector (Read-only catalog; no free-text by Admin)
                Text("1. Nombre de Rifa Oficial (Catálogo Gerencia/Dueño) *:", style = MaterialTheme.typography.labelLarge)
                if (raffleNames.isEmpty()) {
                    Text(
                        "No hay Nombres de Rifa en el catálogo oficial. Solicite a Gerencia o Dueño registrar rifas.",
                        color = RiskRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(raffleNames, key = { it.id }) { rf ->
                            FilterChip(
                                selected = selectedRaffleId == rf.id,
                                onClick = { selectedRaffleId = rf.id },
                                label = { Text(rf.name) },
                                modifier = Modifier.testTag("booth_raffle_opt_${rf.id}")
                            )
                        }
                    }
                }

                // Separate Field 2: Booth Name (Official Accounting Identifier)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("2. Nombre del Puesto (Identificador Contable) *") },
                    supportingText = { Text("Campo independiente del Nombre de Rifa; se refleja en libros contables.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("booth_name_input")
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Ubicación / Punto de Venta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("booth_location_input")
                )
                OutlinedTextField(
                    value = limitTxt,
                    onValueChange = { limitTxt = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("3. Límite de Venta por Número (Por Boleto, C$) *") },
                    supportingText = {
                        Text("Monto máximo que el vendedor puede vender a un número en un solo boleto (no limita el acumulado total en la matriz).")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("booth_limit_input")
                )

                // Custom Booth Logo Image Upload (Zero-Permission Photo Picker -> Persisted Permanently in Room DB)
                Text("4. Logo del Puesto (Guardado en Base de Datos):", style = MaterialTheme.typography.labelLarge)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (customLogoUri.isNotBlank()) ImperialTeal else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    BoothLogoImage(
                                        logoData = customLogoUri,
                                        contentDescription = "Vista previa logo personalizado del puesto",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddPhotoAlternate,
                                            contentDescription = "Sin logo personalizado",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (customLogoUri.isNotBlank()) "Logo cargado y listo para guardar en BD" else "Cargar logo oficial del puesto",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (customLogoUri.isNotBlank()) RiskGreen else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Se guarda permanentemente en la base de datos del puesto para mostrarse en el panel del vendedor y en los boletos.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    boothLogoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("booth_upload_logo_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (customLogoUri.isNotBlank()) "Cambiar Logo" else "Cargar Logo")
                            }
                            if (customLogoUri.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        customLogoUri = ""
                                        logoPickError = null
                                    },
                                    modifier = Modifier.testTag("booth_clear_logo_btn")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Quitar logo", tint = RiskRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Quitar", color = RiskRed)
                                }
                            }
                        }
                        if (logoPickError != null) {
                            Text(logoPickError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = RiskRed)
                        }
                    }
                }

                Text("5. Vendedor / Rotador Disponible (Agregados por Usted) *:", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "Solo se muestran Vendedores y Rotadores agregados por usted sin puesto asignado (1 puesto por usuario; los rotadores registran historial automático para RRHH).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (sellers.isEmpty()) {
                    Text(
                        "No hay Vendedores o Rotadores agregados por usted sin puesto asignado. Cree uno nuevo o libere un puesto.",
                        color = RiskRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    sellers.forEach { s ->
                        val isCurrent = existingBooth?.assignedSellerId == s.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sellerId = s.id }
                                .testTag("booth_seller_opt_${s.username}")
                        ) {
                            RadioButton(selected = sellerId == s.id, onClick = { sellerId = s.id })
                            Text(
                                text = "${s.fullName} (${s.roleEnum.labelEs})${if (isCurrent) " • Actual" else " • Sin puesto"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Text("Modalidad de Tope:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CapMode.entries.forEach { cm ->
                        FilterChip(
                            selected = capMode == cm,
                            onClick = { capMode = cm },
                            label = { Text(cm.labelEs) },
                            modifier = Modifier.testTag("booth_cap_mode_${cm.name}")
                        )
                    }
                }
                if (capMode == CapMode.DYNAMIC) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Regla de Tope Dinámico Automático: cada día el sistema valida todos los puestos con tope dinámico, calcula el promedio de los últimos 3 sorteos del mismo nombre (mínimo C$ 5,000) y actualiza automáticamente el tope de premio máximo de cada sorteo local asignado al puesto.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Text("6. Sorteos Disponibles y Tope de Premio Local por Sorteo *:", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = if (capMode == CapMode.DYNAMIC) {
                        "En Tope Dinámico, el tope local por sorteo se calcula automáticamente al guardar según los últimos 3 sorteos del mismo nombre (mín. C$ 5,000)."
                    } else {
                        "Defina el tope de premio local total (C$) para cada sorteo habilitado en este puesto (tope de premio equivalente, no de venta total)."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                draws.forEach { d ->
                    val checked = d.id in selectedDrawIds
                    val eval = dynamicEvaluations[d.id]
                    val capStr = if (capMode == CapMode.DYNAMIC) {
                        (eval?.adjustedDynamicCap ?: DynamicBoothCapCalculator.MIN_DYNAMIC_CAP).toInt().toString()
                    } else {
                        drawCapsText[d.id] ?: d.maxTotalRiskCap.toInt().toString()
                    }
                    val parsedCap = if (capMode == CapMode.DYNAMIC) {
                        eval?.adjustedDynamicCap ?: DynamicBoothCapCalculator.MIN_DYNAMIC_CAP
                    } else {
                        capStr.toDoubleOrNull() ?: 0.0
                    }
                    val capInvalid = checked && capMode == CapMode.STATIC && parsedCap <= 0.0
                    val equivMaxSale = if (parsedCap > 0.0) parsedCap / d.payoutMultiplier.coerceAtLeast(1.0) else 0.0
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = when {
                                capInvalid -> RiskRed
                                checked -> ImperialTeal.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedDrawIds = if (checked) selectedDrawIds - d.id else selectedDrawIds + d.id
                                    }
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedDrawIds = if (it) selectedDrawIds + d.id else selectedDrawIds - d.id
                                    },
                                    modifier = Modifier.testTag("booth_draw_chk_${d.id}")
                                )
                                Text(
                                    text = "${d.name} (${d.cutoffTime} • ${d.payoutMultiplier.toInt()}x)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                            if (checked) {
                                OutlinedTextField(
                                    value = capStr,
                                    onValueChange = { raw ->
                                        if (capMode == CapMode.STATIC) {
                                            val clean = raw.filter { c -> c.isDigit() || c == '.' }
                                            drawCapsText = drawCapsText + (d.id to clean)
                                        }
                                    },
                                    enabled = capMode == CapMode.STATIC,
                                    readOnly = capMode == CapMode.DYNAMIC,
                                    label = {
                                        Text(
                                            if (capMode == CapMode.DYNAMIC) {
                                                "Tope dinámico calculado • ${d.name} (C$)"
                                            } else {
                                                "Tope de premio local • ${d.name} (C$) *"
                                            }
                                        )
                                    },
                                    supportingText = {
                                        if (capMode == CapMode.DYNAMIC) {
                                            val count = eval?.sampleCount ?: 0
                                            val sum = eval?.sumOfLastDraws ?: 0.0
                                            val avg = eval?.averageAmount ?: 0.0
                                            Text(
                                                if (count > 0) {
                                                    "Últimos $count sorteo(s): suma ${formatMoney(sum)} • prom. ${formatMoney(avg)} → Tope ${formatMoney(parsedCap)} (mín. C$ 5,000)."
                                                } else {
                                                    "Sin historial previo del mismo nombre → Tope mínimo aplicado: ${formatMoney(parsedCap)}."
                                                }
                                            )
                                        } else {
                                            Text(
                                                "Tope de premio total (no venta total). A ${d.payoutMultiplier.toInt()}x = máx. ${formatMoney(equivMaxSale)} en venta por número."
                                            )
                                        }
                                    },
                                    isError = capInvalid,
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 4.dp, bottom = 4.dp)
                                        .testTag("booth_draw_cap_${d.id}")
                                )
                            }
                        }
                    }
                }

                Text("Régimen de Venta:", style = MaterialTheme.typography.labelLarge)
                Column {
                    SalesRegime.entries.forEach { sr ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { regime = sr }) {
                            RadioButton(selected = regime == sr, onClick = { regime = sr })
                            Text(sr.labelEs, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Impresión Física de Boletos", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = printOn, onCheckedChange = { printOn = it })
                }

                if (validationHint != null) {
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskRed,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isFormValid,
                onClick = {
                    onSubmit(
                        selectedRaffleId,
                        name,
                        location,
                        BoothReceiptIcon.STORE.name,
                        customLogoUri,
                        sellerId,
                        parsedLimit,
                        activeSelectedDrawIds.toList(),
                        parsedSelectedDrawCaps,
                        capMode,
                        regime,
                        printOn
                    )
                },
                modifier = Modifier.testTag("save_booth_confirm_btn")
            ) { Text(if (existingBooth == null) "Crear Puesto" else "Guardar Puesto") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
