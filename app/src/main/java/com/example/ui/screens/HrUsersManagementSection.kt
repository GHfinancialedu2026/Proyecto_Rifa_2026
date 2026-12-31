package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrUserEarningsToDate
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.TimeZone

private val HR_MONTHS_ES = listOf(
    1 to "Enero",
    2 to "Febrero",
    3 to "Marzo",
    4 to "Abril",
    5 to "Mayo",
    6 to "Junio",
    7 to "Julio",
    8 to "Agosto",
    9 to "Septiembre",
    10 to "Octubre",
    11 to "Noviembre",
    12 to "Diciembre"
)

internal val HR_MANAGED_USER_ROLES = setOf(
    UserRole.SELLER,
    UserRole.ADMINISTRATOR,
    UserRole.ROTATOR
)

/**
 * HR -> Gestión de Usuarios (Categorized by Salario Fijo vs Comisión, filtered by Name, Month/Year, Role,
 * strictly limited to Sellers, Administrators, and Rotators,
 * with direct access to the dedicated Administrators & Declared Users screen inside the counts panel).
 */
fun LazyListScope.hrUsersManagementItems(
    uiState: MainUiState,
    actor: UserEntity,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    compFilter: CompensationType?,
    onCompFilterChange: (CompensationType?) -> Unit,
    roleFilter: UserRole?,
    onRoleFilterChange: (UserRole?) -> Unit,
    selectedMonth: Int?,
    onSelectMonth: (Int?) -> Unit,
    selectedYear: Int?,
    onSelectYear: (Int?) -> Unit,
    currentYear: Int,
    timeZone: TimeZone,
    onSelectUser: (UserEntity) -> Unit,
    onOpenAdminsDeclaredScreen: () -> Unit,
    onOpenChangeHistory: () -> Unit
) {
    // Strictly show and manage ONLY Vendedores, Administradores, and Rotadores in RRHH -> Usuarios
    val activeUsers = uiState.scopedUsers.filter { !it.isLiquidated && it.roleEnum in HR_MANAGED_USER_ROLES }
    val fixedTotalCount = activeUsers.count { it.compEnum == CompensationType.FIXED }
    val commTotalCount = activeUsers.count { it.compEnum == CompensationType.PERCENTAGE }

    val adminsById = uiState.users
        .filter { it.roleEnum == UserRole.ADMINISTRATOR }
        .associateBy { it.id }

    fun resolveAdminRelationFooter(user: UserEntity): String? {
        if (user.roleEnum == UserRole.ADMINISTRATOR) return null
        val creatorAdmin = adminsById[user.createdByUserId]
        val assignedAdmin = adminsById[user.administratorId]
        return when {
            creatorAdmin != null && (assignedAdmin == null || assignedAdmin.id == creatorAdmin.id) ->
                "Decl.: ${creatorAdmin.fullName}"
            creatorAdmin != null && assignedAdmin != null ->
                "Decl.: ${creatorAdmin.fullName} • Asig.: ${assignedAdmin.fullName}"
            assignedAdmin != null ->
                "Asig.: ${assignedAdmin.fullName}"
            else -> null
        }
    }

    fun resolveLinkedAdmins(user: UserEntity): List<UserEntity> {
        if (user.roleEnum == UserRole.ADMINISTRATOR) return emptyList()
        return listOfNotNull(adminsById[user.createdByUserId], adminsById[user.administratorId]).distinctBy { it.id }
    }

    val activeAdmins = activeUsers.filter { it.roleEnum == UserRole.ADMINISTRATOR }
    val activeAdminsCount = activeAdmins.size
    val fixedPayAdmins = activeAdmins.filter { it.compEnum == CompensationType.FIXED }
    val fixedPayAdminsCount = fixedPayAdmins.size
    val totalFixedAdminsMonthlyPay = fixedPayAdmins.sumOf { HrManagementEngine.resolveMonthlySalaryEquivalent(it) }
    val totalFixedAdminsBiweeklyPay = totalFixedAdminsMonthlyPay / 2.0
    val nonAdminActiveUsers = activeUsers.filter { it.roleEnum != UserRole.ADMINISTRATOR }
    val boothsByAdminId = uiState.booths.groupBy { it.adminId }
    val rotatorIdsByBoothId = uiState.scopedRotatorBoothAssignments
        .filter { it.status != RotatorBoothAssignmentEntity.STATUS_CANCELLED }
        .groupBy { it.boothId }
        .mapValues { (_, list) -> list.map { it.rotatorId }.toSet() }

    fun linkedUsersForAdmin(adminId: String): List<Pair<UserEntity, String>> {
        val adminBooths = boothsByAdminId[adminId].orEmpty()
        return nonAdminActiveUsers.mapNotNull { u ->
            val declared = u.createdByUserId == adminId
            val assigned = u.administratorId == adminId || adminBooths.any { booth ->
                booth.assignedSellerId == u.id ||
                    (u.assignedBoothId.isNotBlank() && booth.id == u.assignedBoothId) ||
                    (u.roleEnum == UserRole.ROTATOR && u.id in rotatorIdsByBoothId[booth.id].orEmpty())
            }
            when {
                declared && assigned -> u to "Declarado y Asignado"
                declared -> u to "Declarado"
                assigned -> u to "Asignado"
                else -> null
            }
        }.sortedWith(compareByDescending<Pair<UserEntity, String>> { it.first.effectiveStartDateMillis }.thenBy { it.first.fullName.lowercase() })
    }

    val availableYears = (activeUsers.map { HrManagementEngine.yearOf(it.effectiveStartDateMillis, timeZone) } +
        listOf(currentYear, currentYear - 1, currentYear - 2))
        .distinct()
        .sortedDescending()

    val orderedRoleFilters = listOf(
        UserRole.SELLER to "Vendedor",
        UserRole.ADMINISTRATOR to "Administrador",
        UserRole.ROTATOR to "Rotador"
    )
    val effectiveRoleFilter = roleFilter?.takeIf { it in HR_MANAGED_USER_ROLES }

    val filtered = activeUsers.filter { u ->
        val linkedAdmins = resolveLinkedAdmins(u)
        val matchesComp = compFilter == null || u.compEnum == compFilter
        val matchesRole = effectiveRoleFilter == null || u.roleEnum == effectiveRoleFilter
        val matchesName = searchQuery.isBlank() ||
            u.fullName.contains(searchQuery, ignoreCase = true) ||
            u.username.contains(searchQuery, ignoreCase = true) ||
            u.idNumber.contains(searchQuery, ignoreCase = true) ||
            u.assignedBoothName.contains(searchQuery, ignoreCase = true) ||
            linkedAdmins.any { adm ->
                adm.fullName.contains(searchQuery, ignoreCase = true) ||
                    adm.username.contains(searchQuery, ignoreCase = true)
            }
        val userMonth = HrManagementEngine.monthOf(u.effectiveStartDateMillis, timeZone)
        val userYear = HrManagementEngine.yearOf(u.effectiveStartDateMillis, timeZone)
        val matchesMonth = selectedMonth == null || userMonth == selectedMonth
        val matchesYear = selectedYear == null || userYear == selectedYear
        matchesComp && matchesRole && matchesName && matchesMonth && matchesYear
    }.sortedWith(compareBy<UserEntity> { it.compEnum.ordinal }.thenBy { it.fullName.lowercase() })

    val fixedUsers = filtered.filter { it.compEnum == CompensationType.FIXED }
    val commissionUsers = filtered.filter { it.compEnum == CompensationType.PERCENTAGE }
    val hasActiveFilters = searchQuery.isNotBlank() ||
        compFilter != null ||
        effectiveRoleFilter != null ||
        selectedMonth != null ||
        selectedYear != null

    // Compact header
    item(key = "hr_users_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Usuarios RRHH",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Vendedores, Administradores y Rotadores",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onOpenChangeHistory,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_users_open_history_btn")
            ) {
                Icon(Icons.Default.HistoryEdu, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Bitácora", style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    // Dedicated Compact Panel showing User Counts + Direct Highlighted Access to Admins & Declared Users Screen
    item(key = "hr_users_count_panel") {
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_users_count_panel")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Cantidad de Usuarios",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (hasActiveFilters) {
                                "${filtered.size} de ${activeUsers.size}"
                            } else {
                                "${activeUsers.size} activos"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HrCompactCountPill(
                        label = "Mostrados",
                        value = "${filtered.size}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(0.9f)
                    )
                    HrCompactCountPill(
                        label = "Fijo",
                        value = "${fixedUsers.size}",
                        accent = ImperialTeal,
                        modifier = Modifier.weight(0.85f)
                    )
                    HrCompactCountPill(
                        label = "Comisión",
                        value = "${commissionUsers.size}",
                        accent = BurnishedGold,
                        modifier = Modifier.weight(0.95f)
                    )
                    // Direct highlighted access to Administrators & their Declared Users screen
                    Surface(
                        onClick = onOpenAdminsDeclaredScreen,
                        shape = RoundedCornerShape(8.dp),
                        color = MidnightNavy,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.5.dp, BurnishedGold),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_open_admins_declared_screen_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .background(Brush.horizontalGradient(listOf(MidnightNavy, InfoBlue)))
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SupervisorAccount,
                                        contentDescription = null,
                                        tint = BurnishedGoldLight,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "$fixedPayAdminsCount/$activeAdminsCount",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BurnishedGoldLight,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "Admins Fijo",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = "Abrir pantalla de administradores y usuarios declarados",
                                tint = BurnishedGoldLight,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Total activos: ${activeUsers.size} • Liquidados: ${uiState.scopedHrContractLiquidations.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Compact Filter Panel (Name search, Month/Year filter, Comp & Role chips)
    item(key = "hr_users_filters") {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    label = { Text("Buscar por nombre, usuario, puesto o admin", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("hr_users_clear_search_btn")
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_users_search_name")
                )

                // Month & Year filter row
                HrMonthYearFilterRow(
                    selectedMonth = selectedMonth,
                    onSelectMonth = onSelectMonth,
                    selectedYear = selectedYear,
                    onSelectYear = onSelectYear,
                    availableYears = availableYears
                )

                // Compensation filter order: Salario Fijo, Comisión (tap active chip again to show both)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = compFilter == CompensationType.FIXED,
                        onClick = { onCompFilterChange(if (compFilter == CompensationType.FIXED) null else CompensationType.FIXED) },
                        label = { Text("Salario Fijo ($fixedTotalCount)", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_comp_filter_fixed")
                    )
                    FilterChip(
                        selected = compFilter == CompensationType.PERCENTAGE,
                        onClick = { onCompFilterChange(if (compFilter == CompensationType.PERCENTAGE) null else CompensationType.PERCENTAGE) },
                        label = { Text("Comisión ($commTotalCount)", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_comp_filter_commission")
                    )
                }

                // Role filter order: Vendedor, Administrador, Rotador, Todos
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    orderedRoleFilters.forEach { (role, label) ->
                        FilterChip(
                            selected = effectiveRoleFilter == role,
                            onClick = { onRoleFilterChange(if (effectiveRoleFilter == role) null else role) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("hr_role_filter_${role.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = effectiveRoleFilter == null,
                        onClick = { onRoleFilterChange(null) },
                        label = { Text("Todos", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("hr_role_filter_all")
                    )
                }
            }
        }
    }

    // Dedicated Summary Banner when filtering by Administrador inside RRHH -> Usuarios
    if (effectiveRoleFilter == UserRole.ADMINISTRATOR) {
        val totalLinkedAcrossFixedAdmins = nonAdminActiveUsers.count { u ->
            fixedPayAdmins.any { adm ->
                u.createdByUserId == adm.id ||
                    u.administratorId == adm.id ||
                    boothsByAdminId[adm.id].orEmpty().any { b ->
                        b.assignedSellerId == u.id ||
                            (u.assignedBoothId.isNotBlank() && b.id == u.assignedBoothId) ||
                            (u.roleEnum == UserRole.ROTATOR && u.id in rotatorIdsByBoothId[b.id].orEmpty())
                    }
            }
        }
        item(key = "hr_users_admin_fixed_pay_summary") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MidnightNavy,
                border = BorderStroke(1.5.dp, BurnishedGold),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_users_admin_fixed_summary_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(MidnightNavy, ImperialTeal)))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ADMINISTRADORES POR PAGO FIJO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = BurnishedGoldLight,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onOpenAdminsDeclaredScreen,
                            border = BorderStroke(1.dp, BurnishedGoldLight),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = BurnishedGoldLight),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("hr_users_admin_open_declared_btn")
                        ) {
                            Icon(Icons.Default.SupervisorAccount, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Vista por Admin", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(
                                    text = "Total Admins Fijo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = "$fixedPayAdminsCount de $activeAdminsCount",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BurnishedGoldLight
                                )
                                Text(
                                    text = "$totalLinkedAcrossFixedAdmins usu. declar./asig.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1.35f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(
                                    text = "Dato Total Pago Fijo (Mes)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = formatMoney(totalFixedAdminsMonthlyPay),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Quinc.: ${formatMoney(totalFixedAdminsBiweeklyPay)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = RiskGreenContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (filtered.isEmpty()) {
        item(key = "hr_users_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No se encontraron usuarios activos con los filtros seleccionados.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    } else {
        if (fixedUsers.isNotEmpty()) {
            item(key = "hr_group_fixed_header") {
                Surface(
                    color = ImperialTeal.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SALARIO FIJO (${fixedUsers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ImperialTeal
                        )
                        Text(
                            text = if (effectiveRoleFilter == UserRole.ADMINISTRATOR) {
                                "Total: ${formatMoney(fixedUsers.sumOf { HrManagementEngine.resolveMonthlySalaryEquivalent(it) })}/mes"
                            } else {
                                "Feriados y prestaciones"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (effectiveRoleFilter == UserRole.ADMINISTRATOR) FontWeight.Bold else FontWeight.Normal,
                            color = ImperialTeal
                        )
                    }
                }
            }
            items(fixedUsers, key = { "hr_user_${it.id}" }) { u ->
                if (effectiveRoleFilter == UserRole.ADMINISTRATOR && u.roleEnum == UserRole.ADMINISTRATOR) {
                    HrAdminWithLinkedUsersCard(
                        admin = u,
                        linkedUsers = linkedUsersForAdmin(u.id),
                        booths = uiState.booths,
                        timeZone = timeZone,
                        onSelectUser = onSelectUser
                    )
                } else {
                    HrUserListItemCard(
                        user = u,
                        booths = uiState.booths,
                        declaringAdminName = null,
                        adminRelationFooter = resolveAdminRelationFooter(u),
                        timeZone = timeZone,
                        onClick = { onSelectUser(u) }
                    )
                }
            }
        }

        if (commissionUsers.isNotEmpty()) {
            item(key = "hr_group_comm_header") {
                Surface(
                    color = BurnishedGold.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "COMISIÓN (${commissionUsers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = BurnishedGold
                        )
                        Text(
                            text = "% sobre ventas",
                            style = MaterialTheme.typography.labelSmall,
                            color = BurnishedGold
                        )
                    }
                }
            }
            items(commissionUsers, key = { "hr_user_${it.id}" }) { u ->
                if (effectiveRoleFilter == UserRole.ADMINISTRATOR && u.roleEnum == UserRole.ADMINISTRATOR) {
                    HrAdminWithLinkedUsersCard(
                        admin = u,
                        linkedUsers = linkedUsersForAdmin(u.id),
                        booths = uiState.booths,
                        timeZone = timeZone,
                        onSelectUser = onSelectUser
                    )
                } else {
                    HrUserListItemCard(
                        user = u,
                        booths = uiState.booths,
                        declaringAdminName = null,
                        adminRelationFooter = resolveAdminRelationFooter(u),
                        timeZone = timeZone,
                        onClick = { onSelectUser(u) }
                    )
                }
            }
        }
    }
}

/**
 * Compact Administrator card used in RRHH -> Usuarios -> Administrador showing
 * the Administrator's salary/info and directly loading all users declared by or assigned to them.
 */
@Composable
private fun HrAdminWithLinkedUsersCard(
    admin: UserEntity,
    linkedUsers: List<Pair<UserEntity, String>>,
    booths: List<BoothEntity>,
    timeZone: TimeZone,
    onSelectUser: (UserEntity) -> Unit
) {
    var expanded by remember(admin.id) { mutableStateOf(true) }
    val fixedLinkedCount = linkedUsers.count { it.first.compEnum == CompensationType.FIXED }
    val commLinkedCount = linkedUsers.count { it.first.compEnum == CompensationType.PERCENTAGE }
    val adminBoothCount = booths.count { it.adminId == admin.id }
    val isFixed = admin.compEnum == CompensationType.FIXED
    val paySummary = if (isFixed) {
        if (admin.fixedSalaryPeriodEnum == FixedSalaryPeriod.BIWEEKLY && admin.biweeklyFixedSalary > 0.0) {
            "${formatMoney(admin.biweeklyFixedSalary)}/quinc. (${formatMoney(HrManagementEngine.resolveMonthlySalaryEquivalent(admin))}/mes)"
        } else {
            "${formatMoney(HrManagementEngine.resolveMonthlySalaryEquivalent(admin))}/mes"
        }
    } else {
        "Comisión ${"%.1f".format(admin.commissionPct)}%"
    }

    SystemTitledPanel(
        title = "${admin.fullName} (@${admin.username})",
        subtitle = "${if (isFixed) "Pago Fijo" else "Comisión"}: $paySummary • $adminBoothCount puesto(s) • ${linkedUsers.size} usuario(s) decl./asig.",
        icon = Icons.Default.AdminPanelSettings,
        headerColor = if (isFixed) ImperialTeal else BurnishedGold,
        bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
        bodySpacing = 5.dp,
        modifier = Modifier.testTag("hr_admin_with_users_card_${admin.id}"),
        headerTrailing = { onHdr ->
            IconButton(
                onClick = { onSelectUser(admin) },
                modifier = Modifier.testTag("hr_admin_open_profile_${admin.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Ver ficha de ${admin.fullName}",
                    tint = onHdr,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Usuarios declarados / asignados (${linkedUsers.size}) • Fijo: $fixedLinkedCount • Com.: $commLinkedCount",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = InfoBlue,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_admin_toggle_users_${admin.id}")
            ) {
                Text(
                    text = if (expanded) "Ocultar" else "Cargar (${linkedUsers.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (expanded) {
            if (linkedUsers.isEmpty()) {
                Text(
                    text = "Sin usuarios declarados ni asignados actualmente.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                linkedUsers.forEach { (u, relationLabel) ->
                    val badgeColor = if (relationLabel.contains("Declarado")) BurnishedGold else InfoBlue
                    HrUserListItemCard(
                        user = u,
                        booths = booths,
                        declaringAdminName = null,
                        adminRelationBadge = relationLabel to badgeColor,
                        adminRelationFooter = "$relationLabel • ${admin.fullName}",
                        timeZone = timeZone,
                        onClick = { onSelectUser(u) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun HrCompactCountPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun HrMonthYearFilterRow(
    selectedMonth: Int?,
    onSelectMonth: (Int?) -> Unit,
    selectedYear: Int?,
    onSelectYear: (Int?) -> Unit,
    availableYears: List<Int>
) {
    var monthExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }

    val monthLabel = selectedMonth?.let { m -> HR_MONTHS_ES.firstOrNull { it.first == m }?.second } ?: "Todos los meses"
    val yearLabel = selectedYear?.toString() ?: "Todos los años"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Month selector
        Box(modifier = Modifier.weight(1.15f)) {
            OutlinedButton(
                onClick = { monthExpanded = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("hr_users_filter_month_btn")
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Mes: $monthLabel",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = monthExpanded,
                onDismissRequest = { monthExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Todos los meses", fontWeight = if (selectedMonth == null) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        onSelectMonth(null)
                        monthExpanded = false
                    },
                    modifier = Modifier.testTag("hr_month_option_all")
                )
                HR_MONTHS_ES.forEach { (monthNum, nameEs) ->
                    DropdownMenuItem(
                        text = { Text(nameEs, fontWeight = if (selectedMonth == monthNum) FontWeight.Bold else FontWeight.Normal) },
                        onClick = {
                            onSelectMonth(monthNum)
                            monthExpanded = false
                        },
                        modifier = Modifier.testTag("hr_month_option_$monthNum")
                    )
                }
            }
        }

        // Year selector
        Box(modifier = Modifier.weight(0.85f)) {
            OutlinedButton(
                onClick = { yearExpanded = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("hr_users_filter_year_btn")
            ) {
                Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Año: $yearLabel",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = yearExpanded,
                onDismissRequest = { yearExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Todos los años", fontWeight = if (selectedYear == null) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        onSelectYear(null)
                        yearExpanded = false
                    },
                    modifier = Modifier.testTag("hr_year_option_all")
                )
                availableYears.forEach { yr ->
                    DropdownMenuItem(
                        text = { Text("$yr", fontWeight = if (selectedYear == yr) FontWeight.Bold else FontWeight.Normal) },
                        onClick = {
                            onSelectYear(yr)
                            yearExpanded = false
                        },
                        modifier = Modifier.testTag("hr_year_option_$yr")
                    )
                }
            }
        }

        if (selectedMonth != null || selectedYear != null) {
            IconButton(
                onClick = {
                    onSelectMonth(null)
                    onSelectYear(null)
                },
                modifier = Modifier.testTag("hr_users_clear_month_year_btn")
            ) {
                Icon(
                    Icons.Default.FilterAltOff,
                    contentDescription = "Limpiar filtro mes y año",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun HrUserListItemCard(
    user: UserEntity,
    booths: List<BoothEntity>,
    declaringAdminName: String?,
    timeZone: TimeZone,
    onClick: () -> Unit,
    adminRelationBadge: Pair<String, Color>? = null,
    adminRelationFooter: String? = null
) {
    val assignedBoothNames = remember(user, booths) {
        HrManagementEngine.resolveAssignedBooths(user, booths)
            .joinToString(", ") { it.name }
            .ifBlank { user.assignedBoothName.ifBlank { "Sin puesto" } }
    }
    val compColor = if (user.compEnum == CompensationType.FIXED) ImperialTeal else BurnishedGold
    val isFixedShiftWorker = user.roleEnum.isStandardSeller && user.compEnum == CompensationType.FIXED
    val paySummary = when {
        isFixedShiftWorker -> {
            val daily = HrManagementEngine.resolveDailyWageEquivalent(user)
            val perDraw = if (daily > 0.0) daily / 3.0 else 0.0
            "Día: ${formatMoney(daily)} • Turno: ${formatMoney(perDraw)}"
        }
        user.compEnum == CompensationType.FIXED -> {
            if (user.fixedSalaryPeriodEnum == FixedSalaryPeriod.BIWEEKLY && user.biweeklyFixedSalary > 0.0) {
                "Salario Neto: ${formatMoney(user.biweeklyFixedSalary)}/quinc."
            } else {
                val netMonthly = HrManagementEngine.resolveMonthlySalaryEquivalent(user)
                "Salario Neto: ${formatMoney(netMonthly)}/mes"
            }
        }
        else -> "Com: ${"%.1f".format(user.commissionPct)}%"
    }
    val effectiveRelationText = adminRelationFooter?.takeIf { it.isNotBlank() }
        ?: declaringAdminName?.takeIf { it.isNotBlank() }?.let { "Decl.: $it" }

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("hr_user_card_${user.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = user.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (adminRelationBadge != null) {
                        val (badgeLabel, badgeColor) = adminRelationBadge
                        Surface(
                            color = badgeColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                maxLines = 1
                            )
                        }
                    }
                    RoleChip(role = user.roleEnum)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = compColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (user.compEnum == CompensationType.FIXED) "Fijo" else "Comisión",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = compColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = paySummary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Ini: ${HrManagementEngine.displayDateOf(user.effectiveStartDateMillis, timeZone)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append("Puesto: $assignedBoothNames")
                        if (!effectiveRelationText.isNullOrBlank()) {
                            append(" • $effectiveRelationText")
                        } else {
                            append(" • Céd: ${user.idNumber.ifBlank { "N/D" }}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!effectiveRelationText.isNullOrBlank()) InfoBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!user.isActive) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "INACTIVO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
            }
        }
    }
}

/**
 * Full User Detail Dialog for HR: displays complete user profile, live earnings & benefits to date,
 * worked vs non-worked draws with sales on assigned booth(s), edit profile, edit benefits, liquidate,
 * and Executive-only delete.
 */
@Composable
fun HrUserDetailDialog(
    user: UserEntity,
    uiState: MainUiState,
    actor: UserEntity,
    timeZone: TimeZone,
    serverNowMillis: Long,
    onEditUser: () -> Unit,
    onEditDailyWage: () -> Unit,
    onEditBenefits: () -> Unit,
    onStartLiquidation: () -> Unit,
    onExecutiveDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isExecutive = actor.roleEnum.isExecutive
    val canEdit = actor.roleEnum == UserRole.HR || isExecutive
    var showDrawsSection by remember { mutableStateOf(true) }
    var drawsDetailTab by remember { mutableIntStateOf(0) } // 0 = No Vendidos, 1 = Vendidos
    var showExecDeleteConfirm by remember { mutableStateOf(false) }
    var exec2FaInput by remember { mutableStateOf("") }

    val snapshot: HrUserEarningsToDate = remember(
        user,
        uiState.booths,
        uiState.scopedDraws,
        uiState.scopedTickets,
        uiState.users,
        uiState.scopedSellerNonWorkedShifts,
        uiState.scopedSubstituteShifts,
        uiState.scopedRotatorBoothAssignments,
        uiState.scopedLoans,
        uiState.scopedHrHolidays,
        uiState.scopedHrBenefitOverrides,
        serverNowMillis
    ) {
        HrManagementEngine.computeUserEarningsAndShiftsToDate(
            user = user,
            allBooths = uiState.booths,
            allDraws = uiState.scopedDraws,
            allTickets = uiState.scopedTickets,
            allUsers = uiState.users,
            nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
            substituteShifts = uiState.scopedSubstituteShifts,
            internalLoans = uiState.scopedLoans,
            holidays = uiState.scopedHrHolidays,
            benefitOverrides = uiState.scopedHrBenefitOverrides,
            asOfMillis = serverNowMillis,
            timeZone = timeZone,
            rotatorAssignments = uiState.scopedRotatorBoothAssignments
        )
    }

    val benefitAccrual = remember(
        user,
        uiState.scopedHrBenefitSettlements,
        uiState.booths,
        uiState.scopedDraws,
        uiState.scopedTickets,
        uiState.users,
        uiState.scopedSellerNonWorkedShifts,
        uiState.scopedSubstituteShifts,
        uiState.scopedRotatorBoothAssignments,
        uiState.scopedLoans,
        uiState.scopedPayrollReceipts,
        uiState.scopedHrHolidays,
        uiState.scopedHrBenefitOverrides,
        serverNowMillis
    ) {
        HrManagementEngine.computeAguinaldoAndVacacionesToDate(
            user = user,
            benefitSettlements = uiState.scopedHrBenefitSettlements,
            allBooths = uiState.booths,
            allDraws = uiState.scopedDraws,
            allTickets = uiState.scopedTickets,
            allUsers = uiState.users,
            nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
            substituteShifts = uiState.scopedSubstituteShifts,
            internalLoans = uiState.scopedLoans,
            payrollReceipts = uiState.scopedPayrollReceipts,
            holidays = uiState.scopedHrHolidays,
            benefitOverrides = uiState.scopedHrBenefitOverrides,
            rotatorAssignments = uiState.scopedRotatorBoothAssignments,
            asOfMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val adminName = remember(user.administratorId, uiState.users) {
        uiState.users.firstOrNull { it.id == user.administratorId }?.fullName ?: "No asignado"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f)
                .widthIn(max = 600.dp)
                .testTag("hr_user_detail_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MidnightNavy)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "@${user.username} • ${user.roleEnum.labelEs} • ${user.compensationDisplayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("hr_user_detail_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar ficha", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Profile Info Card
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Información General", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            HorizontalDivider()
                            HrKeyValueRow("Cédula", user.idNumber.ifBlank { "Sin registrar" })
                            HrKeyValueRow("WhatsApp", user.whatsappContact.ifBlank { "Sin registrar" })
                            HrKeyValueRow("Fecha de Inicio", HrManagementEngine.displayDateOf(user.effectiveStartDateMillis, timeZone))
                            HrKeyValueRow("Antigüedad", HrManagementEngine.formatSeniorityLabel(snapshot.seniorityDays))
                            HrKeyValueRow(
                                "Puesto(s)",
                                snapshot.assignedBooths.joinToString(", ") { it.name }
                                    .ifBlank { user.assignedBoothName.ifBlank { "Sin puesto" } }
                            )
                            HrKeyValueRow("Administrador", adminName)
                            HrKeyValueRow("Estado", if (user.isLiquidated) "LIQUIDADO / BAJA" else if (user.isActive) "ACTIVO" else "INACTIVO")
                            val isFixedShiftWorker = user.roleEnum.isStandardSeller && user.compEnum == CompensationType.FIXED
                            when {
                                isFixedShiftWorker -> {
                                    HrKeyValueRow("Salario por Día (Base 3 Turnos)", formatMoney(snapshot.dailyWageEquivalent), InfoBlue, bold = true)
                                    HrKeyValueRow(
                                        "Pago por Turno (Mañana / Tarde / Noche)",
                                        "${formatMoney(snapshot.shift1Equivalent)} / ${formatMoney(snapshot.shift2Equivalent)} / ${formatMoney(snapshot.shift3Equivalent)}"
                                    )
                                    HrKeyValueRow("Salario Mensual Eq. (30 días)", formatMoney(snapshot.monthlySalaryEquivalent))
                                }
                                user.compEnum == CompensationType.FIXED -> {
                                    if (user.fixedSalaryPeriodEnum == FixedSalaryPeriod.BIWEEKLY && user.biweeklyFixedSalary > 0.0) {
                                        HrKeyValueRow("Salario Neto Quincenal", formatMoney(user.biweeklyFixedSalary), InfoBlue, bold = true)
                                        HrKeyValueRow("Salario Neto Mensual", formatMoney(snapshot.monthlySalaryEquivalent))
                                    } else {
                                        HrKeyValueRow("Salario Neto Mensual", formatMoney(snapshot.monthlySalaryEquivalent), InfoBlue, bold = true)
                                        HrKeyValueRow("Equivalente Quincenal", formatMoney(snapshot.monthlySalaryEquivalent / 2.0))
                                    }
                                }
                                else -> {
                                    HrKeyValueRow("Comisión", "${"%.1f".format(user.commissionPct)}%")
                                }
                            }
                            HrKeyValueRow("Meta / Bono", "${formatMoney(user.salesGoalTarget)} / ${formatMoney(user.goalBonusAmount)}")
                            if (canEdit && isFixedShiftWorker) {
                                Spacer(Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = onEditDailyWage,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_detail_edit_daily_wage_btn")
                                ) {
                                    Icon(Icons.Default.AttachMoney, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Modificar Salario por Día (÷ 3 Turnos)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Live Generated Pay & Benefits To Date
                    val isFixedShiftWorker = user.roleEnum.isStandardSeller && user.compEnum == CompensationType.FIXED
                    ElevatedCard(
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Salario Generado hasta Hoy (${HrManagementEngine.displayDateOf(serverNowMillis, timeZone)})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val earnedRowLabel = when {
                                isFixedShiftWorker -> "Ganado por Turnos Vendidos (${snapshot.workedDraws.size})"
                                user.compEnum == CompensationType.FIXED -> "Salario Neto Devengado hasta Hoy"
                                else -> "Comisión Generada por Ventas"
                            }
                            HrKeyValueRow(
                                earnedRowLabel,
                                formatMoney(snapshot.totalBaseOrCommissionGenerated),
                                RiskGreen
                            )
                            if (snapshot.totalHolidayPayGenerated > 0.0) {
                                HrKeyValueRow("Pago por Feriados (${snapshot.appliedHolidays.size})", "+${formatMoney(snapshot.totalHolidayPayGenerated)}", RiskGreen)
                            }
                            HrKeyValueRow("TOTAL PAGO GENERADO A HOY", formatMoney(snapshot.totalPayGeneratedToDate), RiskGreen, bold = true)
                            if (isFixedShiftWorker) {
                                HorizontalDivider()
                                HrKeyValueRow(
                                    "Total Descontado por Turnos NO Vendidos (${snapshot.nonWorkedDrawsWithSales.size})",
                                    "-${formatMoney(snapshot.totalNonWorkedDeductions)}",
                                    RiskRed,
                                    bold = true
                                )
                                if (snapshot.nonWorkedCoveredCount > 0) {
                                    HrKeyValueRow(
                                        "  • Cubiertos por otro (${snapshot.nonWorkedCoveredCount}) — Desc.",
                                        "-${formatMoney(snapshot.totalCoveredByOthersDeduction)}",
                                        RiskRed
                                    )
                                    HrKeyValueRow(
                                        "  • Equivalente ganado por quien cubrió",
                                        "+${formatMoney(snapshot.totalCoveringUsersEarnedAmount)}",
                                        BurnishedGold,
                                        bold = true
                                    )
                                }
                                if (snapshot.nonWorkedNobodySoldCount > 0) {
                                    HrKeyValueRow(
                                        "  • Nadie vendió en turno/fecha (${snapshot.nonWorkedNobodySoldCount})",
                                        "-${formatMoney(snapshot.totalNobodySoldDeduction)}",
                                        RiskAmber
                                    )
                                }
                            }
                            HorizontalDivider()
                            HrKeyValueRow(
                                "Aguinaldo (desde ${HrManagementEngine.formatDisplayDateKey(benefitAccrual.aguinaldoStartDateKey, timeZone)})",
                                formatMoney(benefitAccrual.aguinaldoGeneratedAmount)
                            )
                            HrKeyValueRow(
                                "Vacaciones (desde ${HrManagementEngine.formatDisplayDateKey(benefitAccrual.vacacionesStartDateKey, timeZone)})",
                                formatMoney(benefitAccrual.vacacionesGeneratedAmount)
                            )
                            HrKeyValueRow("Indemnización / Antigüedad", formatMoney(snapshot.calculatedIndemnizacion))
                            HrKeyValueRow(
                                "TOTAL PRESTACIONES ACUMULADAS",
                                formatMoney(benefitAccrual.combinedGeneratedAmount + snapshot.calculatedIndemnizacion),
                                ImperialTeal,
                                bold = true
                            )
                            if (snapshot.activeLoanBalance > 0.01) {
                                HrKeyValueRow("Saldo Préstamos Internos", "-${formatMoney(snapshot.activeLoanBalance)}", RiskRed)
                            }
                        }
                    }

                    // Detailed 3-Draw Breakdown: STRICTLY for Fixed-Salary Sellers & Rotators
                    if (isFixedShiftWorker) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { showDrawsSection = !showDrawsSection },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Detalle de Sorteos (Mañana / Tarde / Noche)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Vendidos: ${snapshot.workedDraws.size} • NO vendidos: ${snapshot.nonWorkedDrawsWithSales.size} (${snapshot.nonWorkedCoveredCount} cubiertos / ${snapshot.nonWorkedNobodySoldCount} nadie vendió)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (snapshot.nonWorkedDrawsWithSales.isNotEmpty()) RiskRed else RiskGreen
                                    )
                                }
                                Icon(
                                    imageVector = if (showDrawsSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Alternar detalle de sorteos"
                                )
                            }
                            if (showDrawsSection) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = drawsDetailTab == 0,
                                        onClick = { drawsDetailTab = 0 },
                                        label = { Text("NO Vendidos (${snapshot.nonWorkedDrawsWithSales.size})") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("hr_detail_tab_nonworked")
                                    )
                                    FilterChip(
                                        selected = drawsDetailTab == 1,
                                        onClick = { drawsDetailTab = 1 },
                                        label = { Text("Vendidos (${snapshot.workedDraws.size})") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("hr_detail_tab_worked")
                                    )
                                }
                                HorizontalDivider()

                                if (drawsDetailTab == 0) {
                                    if (snapshot.nonWorkedDrawsWithSales.isEmpty()) {
                                        Text(
                                            text = "Sin sorteos faltantes registrados en los turnos Mañana, Tarde y Noche.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        snapshot.nonWorkedDrawsWithSales.take(25).forEach { row ->
                                            val cardTint = if (row.nobodySold) RiskAmber.copy(alpha = 0.10f) else RiskRed.copy(alpha = 0.08f)
                                            val badgeColor = if (row.nobodySold) RiskAmber else RiskRed
                                            Surface(
                                                color = cardTint,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.30f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "${row.dateKey} • ${row.shiftSlot.labelEs} (${row.drawName})",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Surface(
                                                            color = badgeColor.copy(alpha = 0.18f),
                                                            shape = RoundedCornerShape(6.dp)
                                                        ) {
                                                            Text(
                                                                text = if (row.nobodySold) "NADIE VENDIÓ" else "CUBIERTO",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = badgeColor,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = "Puesto: ${row.boothName}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (row.nobodySold) {
                                                        Text(
                                                            text = "Nadie pudo vender en este turno y fecha (0 boletos • C$ 0)",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = RiskAmber
                                                        )
                                                    } else {
                                                        Text(
                                                            text = "Realizado por: ${row.soldByName} • Venta: ${formatMoney(row.salesAmount)} (${row.ticketCount} bol.)",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "Descuento: -${formatMoney(row.earnedOrDeductedAmount)}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = RiskRed
                                                        )
                                                        if (!row.nobodySold && row.coveringUserEarnedAmount > 0.0) {
                                                            Text(
                                                                text = "Ganancia suplente: +${formatMoney(row.coveringUserEarnedAmount)}",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = BurnishedGold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    if (snapshot.workedDraws.isEmpty()) {
                                        Text(
                                            text = "Aún no registra sorteos vendidos en este periodo.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        snapshot.workedDraws.take(25).forEach { row ->
                                            Surface(
                                                color = RiskGreen.copy(alpha = 0.08f),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.25f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "${row.dateKey} • ${row.shiftSlot.labelEs} (${row.drawName})",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = "${row.boothName} • Venta: ${formatMoney(row.salesAmount)} (${row.ticketCount} bol.)",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = "+${formatMoney(row.earnedOrDeductedAmount)}",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = RiskGreen
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }

                    // Action Buttons (Ingresos Mes/Año removed; Aguin./Vacac. opens live accrual & settlement dialog)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canEdit) {
                            Button(
                                onClick = onEditUser,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_detail_edit_user_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Editar Usuario")
                            }
                        }
                        OutlinedButton(
                            onClick = onEditBenefits,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_detail_edit_benefits_btn")
                        ) {
                            Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Aguin./Vacac.", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (canEdit && !user.isLiquidated && user.roleEnum != UserRole.OWNER) {
                        Button(
                            onClick = onStartLiquidation,
                            colors = ButtonDefaults.buttonColors(containerColor = RiskAmber, contentColor = DeepInkText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("hr_detail_liquidate_btn")
                        ) {
                            Icon(Icons.Default.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Liquidar / Baja", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Strict deletion permission: ONLY Management & Owner can delete permanently; HR uses Liquidation only
                    if (isExecutive && user.roleEnum != UserRole.OWNER) {
                        OutlinedButton(
                            onClick = { showExecDeleteConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("hr_detail_exec_delete_btn")
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Eliminar Permanentemente (Solo Gerencia / Dueño)")
                        }
                    } else if (actor.roleEnum == UserRole.HR) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Normativa RRHH: El departamento de RRHH no puede eliminar usuarios. Para dar de baja a un colaborador, utilice el proceso oficial de Liquidación.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExecDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showExecDeleteConfirm = false },
            title = { Text("Eliminar Usuario Permanentemente", fontWeight = FontWeight.ExtraBold, color = RiskRed) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Esta acción elimina definitivamente a ${user.fullName} (@${user.username}) y queda registrada en el Historial de Eliminaciones.")
                    OutlinedTextField(
                        value = exec2FaInput,
                        onValueChange = { exec2FaInput = it },
                        label = { Text("Código 2FA de ${actor.roleEnum.labelEs}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("hr_exec_delete_2fa_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onExecutiveDelete(exec2FaInput)
                        showExecDeleteConfirm = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("hr_exec_delete_confirm_btn")
                ) {
                    Text("Confirmar Eliminación")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExecDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

/**
 * Full Edit User Dialog for HR / Management / Owner.
 * Start Date (`Fecha de Inicio`) is STRICTLY editable only by Management & Owner.
 */
@Composable
fun HrEditUserDialog(
    target: UserEntity,
    actor: UserEntity,
    timeZone: TimeZone,
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        idNumber: String,
        whatsappContact: String,
        role: UserRole,
        compensationType: CompensationType,
        fixedSalaryPeriod: FixedSalaryPeriod,
        commissionPct: Double,
        monthlyFixedSalary: Double,
        biweeklyFixedSalary: Double,
        dailyWage: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        salesGoalTarget: Double,
        cashHoldingLimit: Double,
        isActive: Boolean,
        newStartDateMillis: Long?
    ) -> Unit
) {
    val canEditStartDate = actor.roleEnum.isExecutive

    var fullName by remember(target.id) { mutableStateOf(target.fullName) }
    var idNumber by remember(target.id) { mutableStateOf(target.idNumber) }
    var whatsapp by remember(target.id) { mutableStateOf(target.whatsappContact) }
    var selectedRole by remember(target.id) { mutableStateOf(target.roleEnum) }
    var selectedComp by remember(target.id) { mutableStateOf(target.compEnum) }
    var selectedFixedPeriod by remember(target.id) { mutableStateOf(target.fixedSalaryPeriodEnum) }
    var commissionPctTxt by remember(target.id) { mutableStateOf(target.commissionPct.toString()) }
    var monthlySalaryTxt by remember(target.id) { mutableStateOf(target.monthlyFixedSalary.toInt().toString()) }
    var biweeklySalaryTxt by remember(target.id) { mutableStateOf(target.biweeklyFixedSalary.toInt().toString()) }
    var dailyWageTxt by remember(target.id) { mutableStateOf(target.dailyWage.toInt().toString()) }
    var shift1Txt by remember(target.id) { mutableStateOf(target.shift1Wage.toInt().toString()) }
    var shift2Txt by remember(target.id) { mutableStateOf(target.shift2Wage.toInt().toString()) }
    var shift3Txt by remember(target.id) { mutableStateOf(target.shift3Wage.toInt().toString()) }
    var goalBonusTxt by remember(target.id) { mutableStateOf(target.goalBonusAmount.toInt().toString()) }
    var salesGoalTxt by remember(target.id) { mutableStateOf(target.salesGoalTarget.toInt().toString()) }
    var cashLimitTxt by remember(target.id) { mutableStateOf(target.cashHoldingLimit.toInt().toString()) }
    var isActive by remember(target.id) { mutableStateOf(target.isActive) }
    var startDateKey by remember(target.id) {
        mutableStateOf(HrManagementEngine.dayKeyOf(target.effectiveStartDateMillis, timeZone))
    }
    var dateError by remember { mutableStateOf<String?>(null) }

    val editableRoles = remember(target.roleEnum) {
        listOf(UserRole.SELLER, UserRole.ADMINISTRATOR, UserRole.ROTATOR)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hr_edit_user_dialog"),
        title = {
            Text("Editar Información: ${target.fullName}", fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nombre Completo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hr_edit_fullname")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = idNumber,
                        onValueChange = { idNumber = it },
                        label = { Text("Cédula") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = whatsapp,
                        onValueChange = { whatsapp = it.filter { ch -> ch.isDigit() } },
                        label = { Text("WhatsApp") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Start Date field (strictly locked for HR; editable ONLY by Management & Owner via Calendar)
                SystemCalendarDateButton(
                    label = "Fecha de Inicio",
                    dateKey = startDateKey,
                    onDateSelected = {
                        if (canEditStartDate) {
                            startDateKey = it
                            dateError = null
                        }
                    },
                    timeZone = timeZone,
                    dialogTitle = "Seleccionar Fecha de Inicio",
                    enabled = canEditStartDate,
                    isError = dateError != null,
                    supportingText = dateError ?: if (canEditStartDate) {
                        "Facultad Gerencia/Dueño habilitada • Toque para abrir calendario"
                    } else {
                        "Bloqueado: Solo Gerencia y Dueño pueden modificar la fecha de inicio"
                    },
                    testTag = "hr_edit_start_date",
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Tipo / Rol de Usuario", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    editableRoles.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.labelEs) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text("Modalidad de Pago", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedComp == CompensationType.FIXED,
                        onClick = { selectedComp = CompensationType.FIXED },
                        label = { Text("Salario Fijo") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedComp == CompensationType.PERCENTAGE,
                        onClick = { selectedComp = CompensationType.PERCENTAGE },
                        label = { Text("Comisión (%)") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                }

                val isFixedShiftRole = selectedRole.isStandardSeller && selectedComp == CompensationType.FIXED
                if (selectedComp == CompensationType.FIXED) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedFixedPeriod == FixedSalaryPeriod.STANDARD,
                            onClick = { selectedFixedPeriod = FixedSalaryPeriod.STANDARD },
                            label = { Text(if (isFixedShiftRole) "Fijo Estándar" else "Neto Mensual") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = selectedFixedPeriod == FixedSalaryPeriod.BIWEEKLY,
                            onClick = { selectedFixedPeriod = FixedSalaryPeriod.BIWEEKLY },
                            label = { Text(if (isFixedShiftRole) "Fijo Quincenal" else "Neto Quincenal") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = monthlySalaryTxt,
                            onValueChange = { raw ->
                                monthlySalaryTxt = raw
                                if (!isFixedShiftRole) {
                                    val m = raw.trim().toDoubleOrNull()
                                    if (m != null && m > 0.0) {
                                        biweeklySalaryTxt = kotlin.math.round(m / 2.0).toInt().toString()
                                        dailyWageTxt = (kotlin.math.round((m / 30.0) * 100.0) / 100.0).toString()
                                    }
                                }
                            },
                            label = { Text(if (isFixedShiftRole) "Mensual C$" else "Salario Neto Mensual C$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = biweeklySalaryTxt,
                            onValueChange = { raw ->
                                biweeklySalaryTxt = raw
                                if (!isFixedShiftRole) {
                                    val b = raw.trim().toDoubleOrNull()
                                    if (b != null && b > 0.0) {
                                        val m = b * 2.0
                                        monthlySalaryTxt = kotlin.math.round(m).toInt().toString()
                                        dailyWageTxt = (kotlin.math.round((m / 30.0) * 100.0) / 100.0).toString()
                                    }
                                }
                            },
                            label = { Text(if (isFixedShiftRole) "Quincenal C$" else "Salario Neto Quincenal C$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (isFixedShiftRole) {
                        val parsedDaily = dailyWageTxt.trim().toDoubleOrNull() ?: 0.0
                        OutlinedTextField(
                            value = dailyWageTxt,
                            onValueChange = { raw ->
                                dailyWageTxt = raw
                                val d = raw.trim().toDoubleOrNull()
                                if (d != null && d > 0.0) {
                                    val third = kotlin.math.round((d / 3.0) * 100.0) / 100.0
                                    shift1Txt = if (third % 1.0 == 0.0) third.toInt().toString() else third.toString()
                                    shift2Txt = shift1Txt
                                    val rem = kotlin.math.round((d - third - third).coerceAtLeast(0.0) * 100.0) / 100.0
                                    shift3Txt = if (rem % 1.0 == 0.0) rem.toInt().toString() else rem.toString()
                                    biweeklySalaryTxt = kotlin.math.round(d * 15.0).toInt().toString()
                                    monthlySalaryTxt = kotlin.math.round(d * 30.0).toInt().toString()
                                }
                            },
                            label = { Text("Salario por Día C$ (Base 3 Turnos)") },
                            supportingText = {
                                if (parsedDaily > 0.0) {
                                    Text("Equivalente por turno (Mañana / Tarde / Noche): ${formatMoney(parsedDaily / 3.0)} c/u")
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("hr_edit_daily_wage_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = shift1Txt,
                                onValueChange = { shift1Txt = it },
                                label = { Text("Mañana") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = shift2Txt,
                                onValueChange = { shift2Txt = it },
                                label = { Text("Tarde") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = shift3Txt,
                                onValueChange = { shift3Txt = it },
                                label = { Text("Noche") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Text(
                            text = "Este rol devenga salario neto fijo (mensual/quincenal), no por turnos ni sorteos.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = commissionPctTxt,
                        onValueChange = { commissionPctTxt = it },
                        label = { Text("Porcentaje de Comisión (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = salesGoalTxt,
                        onValueChange = { salesGoalTxt = it },
                        label = { Text("Meta Venta C$") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = goalBonusTxt,
                        onValueChange = { goalBonusTxt = it },
                        label = { Text("Bono Meta C$") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = cashLimitTxt,
                    onValueChange = { cashLimitTxt = it },
                    label = { Text("Límite de Efectivo en Mano C$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Usuario Activo", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedStart = if (canEditStartDate) {
                        val ms = HrManagementEngine.parseDateKeyToStartMillis(startDateKey, timeZone)
                        if (ms == null) {
                            dateError = "Use formato AAAA-MM-DD"
                            return@Button
                        }
                        ms
                    } else null

                    val saveIsFixedShiftRole = selectedRole.isStandardSeller && selectedComp == CompensationType.FIXED
                    val saveMonthly = monthlySalaryTxt.toDoubleOrNull() ?: target.monthlyFixedSalary
                    val saveBiweekly = biweeklySalaryTxt.toDoubleOrNull() ?: target.biweeklyFixedSalary
                    val saveDaily = if (saveIsFixedShiftRole) {
                        dailyWageTxt.toDoubleOrNull() ?: target.dailyWage
                    } else if (selectedComp == CompensationType.FIXED) {
                        if (saveMonthly > 0.0) kotlin.math.round((saveMonthly / 30.0) * 100.0) / 100.0
                        else if (saveBiweekly > 0.0) kotlin.math.round((saveBiweekly / 15.0) * 100.0) / 100.0
                        else target.dailyWage
                    } else 0.0
                    onSave(
                        fullName,
                        idNumber,
                        whatsapp,
                        selectedRole,
                        selectedComp,
                        selectedFixedPeriod,
                        commissionPctTxt.toDoubleOrNull() ?: target.commissionPct,
                        saveMonthly,
                        saveBiweekly,
                        saveDaily,
                        if (saveIsFixedShiftRole) shift1Txt.toDoubleOrNull() ?: target.shift1Wage else 0.0,
                        if (saveIsFixedShiftRole) shift2Txt.toDoubleOrNull() ?: target.shift2Wage else 0.0,
                        if (saveIsFixedShiftRole) shift3Txt.toDoubleOrNull() ?: target.shift3Wage else 0.0,
                        goalBonusTxt.toDoubleOrNull() ?: target.goalBonusAmount,
                        salesGoalTxt.toDoubleOrNull() ?: target.salesGoalTarget,
                        cashLimitTxt.toDoubleOrNull() ?: target.cashHoldingLimit,
                        isActive,
                        parsedStart
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("hr_edit_user_save_btn")
            ) {
                Text("Guardar Cambios", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * Quick HR Dialog to modify a Seller/Rotator's daily salary (`Salario por Día`) and automatically
 * compute the per-draw earning across the 3 main daily draws (Mañana, Tarde, Noche).
 */
@Composable
fun HrEditDailyWageDialog(
    target: UserEntity,
    onDismiss: () -> Unit,
    onSave: (
        newDailyWage: Double,
        customShift1Wage: Double?,
        customShift2Wage: Double?,
        customShift3Wage: Double?
    ) -> Unit
) {
    val initialDaily = remember(target.id) {
        HrManagementEngine.resolveDailyWageEquivalent(target).takeIf { it > 0.0 }
            ?: target.dailyWage.takeIf { it > 0.0 }
            ?: 300.0
    }
    var dailyTxt by remember(target.id) {
        mutableStateOf(if (initialDaily % 1.0 == 0.0) initialDaily.toInt().toString() else initialDaily.toString())
    }
    var customizePerShift by remember(target.id) { mutableStateOf(false) }
    var s1Txt by remember(target.id) {
        val v = HrManagementEngine.resolvePerDrawWage(target, com.example.data.repository.HrMainShiftSlot.MANANA)
            .takeIf { it > 0.0 } ?: (initialDaily / 3.0)
        mutableStateOf(if (v % 1.0 == 0.0) v.toInt().toString() else "%.2f".format(v))
    }
    var s2Txt by remember(target.id) {
        val v = HrManagementEngine.resolvePerDrawWage(target, com.example.data.repository.HrMainShiftSlot.TARDE)
            .takeIf { it > 0.0 } ?: (initialDaily / 3.0)
        mutableStateOf(if (v % 1.0 == 0.0) v.toInt().toString() else "%.2f".format(v))
    }
    var s3Txt by remember(target.id) {
        val v = HrManagementEngine.resolvePerDrawWage(target, com.example.data.repository.HrMainShiftSlot.NOCHE)
            .takeIf { it > 0.0 } ?: (initialDaily / 3.0)
        mutableStateOf(if (v % 1.0 == 0.0) v.toInt().toString() else "%.2f".format(v))
    }

    val parsedDaily = dailyTxt.trim().toDoubleOrNull() ?: 0.0
    val equalPerDraw = if (parsedDaily > 0.0) parsedDaily / 3.0 else 0.0
    val previewS1 = if (customizePerShift) (s1Txt.trim().toDoubleOrNull() ?: 0.0) else equalPerDraw
    val previewS2 = if (customizePerShift) (s2Txt.trim().toDoubleOrNull() ?: 0.0) else equalPerDraw
    val previewS3 = if (customizePerShift) (s3Txt.trim().toDoubleOrNull() ?: 0.0) else equalPerDraw
    val effectiveDailyPreview = if (customizePerShift) (previewS1 + previewS2 + previewS3) else parsedDaily

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hr_edit_daily_wage_dialog"),
        title = {
            Text(
                text = "Salario por Día — ${target.fullName}",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "El salario del ${target.roleEnum.labelEs} se calcula por sorteos vendidos tomando como base los 3 sorteos principales diarios (Mañana, Tarde y Noche).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = dailyTxt,
                    onValueChange = { raw ->
                        dailyTxt = raw.filter { it.isDigit() || it == '.' }
                        val d = dailyTxt.toDoubleOrNull()
                        if (d != null && d > 0.0 && !customizePerShift) {
                            val third = kotlin.math.round((d / 3.0) * 100.0) / 100.0
                            val lbl = if (third % 1.0 == 0.0) third.toInt().toString() else third.toString()
                            s1Txt = lbl
                            s2Txt = lbl
                            val rem = kotlin.math.round((d - third - third).coerceAtLeast(0.0) * 100.0) / 100.0
                            s3Txt = if (rem % 1.0 == 0.0) rem.toInt().toString() else rem.toString()
                        }
                    },
                    label = { Text("Salario por Día (C$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_quick_daily_wage_input")
                )

                Surface(
                    color = InfoBlue.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Equivalente por Sorteo (3 Sorteos Diarios)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = InfoBlue
                        )
                        HrKeyValueRow("Sorteo Mañana", formatMoney(previewS1), RiskGreen, bold = true)
                        HrKeyValueRow("Sorteo Tarde", formatMoney(previewS2), RiskGreen, bold = true)
                        HrKeyValueRow("Sorteo Noche", formatMoney(previewS3), RiskGreen, bold = true)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        HrKeyValueRow("Total Diario (3 sorteos)", formatMoney(effectiveDailyPreview), bold = true)
                        HrKeyValueRow("Equivalente Quincenal (15 días)", formatMoney(effectiveDailyPreview * 15.0))
                        HrKeyValueRow("Equivalente Mensual (30 días)", formatMoney(effectiveDailyPreview * 30.0))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { customizePerShift = !customizePerShift },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Personalizar monto por sorteo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Switch(checked = customizePerShift, onCheckedChange = { customizePerShift = it })
                }

                if (customizePerShift) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = s1Txt,
                            onValueChange = { s1Txt = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Mañana") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = s2Txt,
                            onValueChange = { s2Txt = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Tarde") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = s3Txt,
                            onValueChange = { s3Txt = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Noche") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = effectiveDailyPreview > 0.0,
                onClick = {
                    if (customizePerShift) {
                        onSave(effectiveDailyPreview, previewS1, previewS2, previewS3)
                    } else {
                        onSave(parsedDaily, null, null, null)
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_quick_daily_wage_save_btn")
            ) {
                Text("Guardar Salario Diario", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
internal fun HrKeyValueRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}
