package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.TimeZone

/**
 * Dedicated HR screen displaying:
 * - Total count of Fixed-Pay Administrators and their total Fixed-Pay salary data (Monthly & Biweekly).
 * - Quick filter for Fixed-Pay vs Commission vs All Administrators.
 * - Horizontal scrollable Administrator selector loading all users declared by OR assigned to each Administrator.
 * - Users ordered by start date descending (newest -> oldest), distinguishing Declarado vs Asignado.
 */
@Composable
fun HrAdminsDeclaredUsersScreen(
    uiState: MainUiState,
    currentYear: Int,
    timeZone: TimeZone,
    onSelectUser: (UserEntity) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var searchQuery by remember { mutableStateOf("") }
    var adminCompFilter by remember { mutableStateOf<CompensationType?>(null) }
    var selectedAdminId by remember { mutableStateOf<String?>(null) }

    val activeUsers = remember(uiState.scopedUsers) {
        uiState.scopedUsers.filter { !it.isLiquidated && it.roleEnum in HR_MANAGED_USER_ROLES }
    }
    val nonAdminUsers = remember(activeUsers) {
        activeUsers.filter { it.roleEnum != UserRole.ADMINISTRATOR }
    }
    val allAdministrators = remember(activeUsers) {
        activeUsers
            .filter { it.roleEnum == UserRole.ADMINISTRATOR }
            .sortedBy { it.fullName.lowercase() }
    }
    val fixedPayAdministrators = remember(allAdministrators) {
        allAdministrators.filter { it.compEnum == CompensationType.FIXED }
    }
    val commissionAdministrators = remember(allAdministrators) {
        allAdministrators.filter { it.compEnum == CompensationType.PERCENTAGE }
    }
    val totalFixedAdminsMonthlyPay = remember(fixedPayAdministrators) {
        fixedPayAdministrators.sumOf { HrManagementEngine.resolveMonthlySalaryEquivalent(it) }
    }
    val totalFixedAdminsBiweeklyPay = totalFixedAdminsMonthlyPay / 2.0

    val administrators = remember(allAdministrators, adminCompFilter) {
        when (adminCompFilter) {
            CompensationType.FIXED -> fixedPayAdministrators
            CompensationType.PERCENTAGE -> commissionAdministrators
            null -> allAdministrators
        }
    }

    val usersById = remember(uiState.users) {
        uiState.users.associateBy { it.id }
    }
    val adminsById = remember(uiState.users) {
        uiState.users
            .filter { it.roleEnum == UserRole.ADMINISTRATOR }
            .associateBy { it.id }
    }
    val boothsByAdminId = remember(uiState.booths) {
        uiState.booths.groupBy { it.adminId }
    }
    val rotatorIdsByBoothId = remember(uiState.scopedRotatorBoothAssignments) {
        uiState.scopedRotatorBoothAssignments
            .filter { it.status != RotatorBoothAssignmentEntity.STATUS_CANCELLED }
            .groupBy { it.boothId }
            .mapValues { (_, list) -> list.map { it.rotatorId }.toSet() }
    }

    fun isDeclaredByAdmin(user: UserEntity, adminId: String): Boolean {
        return user.roleEnum != UserRole.ADMINISTRATOR && user.createdByUserId == adminId
    }

    fun isAssignedToAdmin(user: UserEntity, adminId: String): Boolean {
        if (user.roleEnum == UserRole.ADMINISTRATOR) return false
        if (user.administratorId == adminId) return true
        val adminBooths = boothsByAdminId[adminId].orEmpty()
        return adminBooths.any { booth ->
            booth.assignedSellerId == user.id ||
                (user.assignedBoothId.isNotBlank() && booth.id == user.assignedBoothId) ||
                (user.roleEnum == UserRole.ROTATOR && user.id in rotatorIdsByBoothId[booth.id].orEmpty())
        }
    }

    fun belongsToAdmin(user: UserEntity, adminId: String): Boolean {
        return isDeclaredByAdmin(user, adminId) || isAssignedToAdmin(user, adminId)
    }

    val totalLinkedByAdminId = remember(nonAdminUsers, allAdministrators, boothsByAdminId, rotatorIdsByBoothId) {
        allAdministrators.associate { adm ->
            adm.id to nonAdminUsers.count { u -> belongsToAdmin(u, adm.id) }
        }
    }

    val totalUsersUnderFixedAdmins = remember(nonAdminUsers, fixedPayAdministrators, boothsByAdminId, rotatorIdsByBoothId) {
        val fixedIds = fixedPayAdministrators.map { it.id }
        nonAdminUsers.count { u -> fixedIds.any { admId -> belongsToAdmin(u, admId) } }
    }

    val effectiveSelectedAdmin = remember(administrators, selectedAdminId) {
        administrators.firstOrNull { it.id == selectedAdminId } ?: administrators.firstOrNull()
    }

    // All users declared by OR assigned to the selected administrator matching the search query, ordered by start date DESC (mayor a menor)
    val filteredAdminUsers = remember(nonAdminUsers, effectiveSelectedAdmin, searchQuery, boothsByAdminId, rotatorIdsByBoothId, usersById) {
        val adminId = effectiveSelectedAdmin?.id ?: return@remember emptyList()
        nonAdminUsers.filter { u ->
            if (!belongsToAdmin(u, adminId)) return@filter false
            if (searchQuery.isBlank()) return@filter true
            val declared = isDeclaredByAdmin(u, adminId)
            val assigned = isAssignedToAdmin(u, adminId)
            val relationKeywords = buildString {
                if (declared) append("declarado ")
                if (assigned) append("asignado ")
            }
            val creatorName = usersById[u.createdByUserId]?.fullName.orEmpty()
            val boothNames = HrManagementEngine
                .resolveAssignedBooths(u, uiState.booths)
                .joinToString(" ") { it.name }
            u.fullName.contains(searchQuery, ignoreCase = true) ||
                u.username.contains(searchQuery, ignoreCase = true) ||
                u.idNumber.contains(searchQuery, ignoreCase = true) ||
                u.assignedBoothName.contains(searchQuery, ignoreCase = true) ||
                boothNames.contains(searchQuery, ignoreCase = true) ||
                creatorName.contains(searchQuery, ignoreCase = true) ||
                relationKeywords.contains(searchQuery, ignoreCase = true)
        }.sortedWith(
            compareByDescending<UserEntity> { it.effectiveStartDateMillis }
                .thenBy { it.fullName.lowercase() }
        )
    }

    val totalAdminUsersCount = filteredAdminUsers.size
    val fixedFilteredCount = filteredAdminUsers.count { it.compEnum == CompensationType.FIXED }
    val commFilteredCount = filteredAdminUsers.count { it.compEnum == CompensationType.PERCENTAGE }
    val declaredCountForSelected = effectiveSelectedAdmin?.let { adm ->
        filteredAdminUsers.count { isDeclaredByAdmin(it, adm.id) }
    } ?: 0
    val assignedOnlyCountForSelected = effectiveSelectedAdmin?.let { adm ->
        filteredAdminUsers.count { !isDeclaredByAdmin(it, adm.id) && isAssignedToAdmin(it, adm.id) }
    } ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("hr_admins_declared_screen")
    ) {
        // Highlighted Screen Top Bar
        Surface(
            shadowElevation = 4.dp,
            color = MidnightNavy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(MidnightNavy, InfoBlue)))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("hr_admins_declared_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver a Usuarios RRHH",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Administradores y Usuarios",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = effectiveSelectedAdmin?.let { "Admin: ${it.fullName} • Declarados y asignados" }
                            ?: "Sin administradores activos",
                        style = MaterialTheme.typography.labelSmall,
                        color = BurnishedGoldLight,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Hero Summary: Total Count & Total Fixed-Pay Data of Fixed-Salary Administrators
            item(key = "hr_admins_fixed_pay_totals") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MidnightNavy,
                    border = BorderStroke(1.5.dp, BurnishedGold),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_admins_fixed_pay_totals_panel")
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "ADMINISTRADORES POR PAGO FIJO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BurnishedGoldLight,
                                    maxLines = 2
                                )
                            }
                            Surface(
                                color = BurnishedGold,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${fixedPayAdministrators.size} de ${allAdministrators.size} admins",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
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
                                        text = "Total Admins Pago Fijo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 2
                                    )
                                    Text(
                                        text = "${fixedPayAdministrators.size}",
                                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BurnishedGoldLight
                                    )
                                    Text(
                                        text = "$totalUsersUnderFixedAdmins usu. a cargo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1.45f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Text(
                                        text = "Dato Total Pago Fijo (Mes)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 2
                                    )
                                    Text(
                                        text = formatMoney(totalFixedAdminsMonthlyPay),
                                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Quinc.: ${formatMoney(totalFixedAdminsBiweeklyPay)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = RiskGreenContainer,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Selected Admin Users Summary: Total (Declarados/Asignados), Fijo, Comisión
            item(key = "hr_admins_declared_summary") {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_admins_declared_summary_panel")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HrCompactCountPill(
                            label = "Decl. / Asig.",
                            value = "$totalAdminUsersCount",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        HrCompactCountPill(
                            label = "Fijo",
                            value = "$fixedFilteredCount",
                            accent = ImperialTeal,
                            modifier = Modifier.weight(1f)
                        )
                        HrCompactCountPill(
                            label = "Comisión",
                            value = "$commFilteredCount",
                            accent = BurnishedGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Compact Search + Admin Compensation Filter + Horizontal Scrollable Administrators Selector
            item(key = "hr_admins_declared_filters") {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = {
                                Text(
                                    "Buscar usuario, cédula, puesto o tipo",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = if (searchQuery.isNotBlank()) {
                                {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.testTag("hr_admins_declared_clear_search_btn")
                                    ) {
                                        Icon(Icons.Default.Clear, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else null,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hr_admins_declared_search_input")
                        )

                        // Admin Compensation Mode Filter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = adminCompFilter == null,
                                onClick = { adminCompFilter = null },
                                label = { Text("Todos Admins (${allAdministrators.size})") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_admins_comp_filter_all")
                            )
                            FilterChip(
                                selected = adminCompFilter == CompensationType.FIXED,
                                onClick = {
                                    adminCompFilter = if (adminCompFilter == CompensationType.FIXED) null else CompensationType.FIXED
                                },
                                label = { Text("Pago Fijo (${fixedPayAdministrators.size})") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_admins_comp_filter_fixed")
                            )
                            if (commissionAdministrators.isNotEmpty()) {
                                FilterChip(
                                    selected = adminCompFilter == CompensationType.PERCENTAGE,
                                    onClick = {
                                        adminCompFilter = if (adminCompFilter == CompensationType.PERCENTAGE) null else CompensationType.PERCENTAGE
                                    },
                                    label = { Text("Comisión (${commissionAdministrators.size})") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_admins_comp_filter_comm")
                                )
                            }
                        }

                        // Horizontal scrollable Administrators menu (strictly individual administrators)
                        if (administrators.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                administrators.forEach { admin ->
                                    val count = totalLinkedByAdminId[admin.id] ?: 0
                                    val isSelected = effectiveSelectedAdmin?.id == admin.id
                                    val modeTag = if (admin.compEnum == CompensationType.FIXED) "Fijo" else "Com."
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedAdminId = admin.id },
                                        label = {
                                            Text(
                                                text = "${admin.fullName} • $modeTag ($count)",
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("hr_declared_admin_filter_${admin.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (effectiveSelectedAdmin == null) {
                item(key = "hr_admins_declared_no_admins") {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay administradores activos con el filtro seleccionado.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                val adminBoothCount = uiState.booths.count { it.adminId == effectiveSelectedAdmin.id }
                val adminPayLabel = if (effectiveSelectedAdmin.compEnum == CompensationType.FIXED) {
                    if (effectiveSelectedAdmin.fixedSalaryPeriodEnum == FixedSalaryPeriod.BIWEEKLY && effectiveSelectedAdmin.biweeklyFixedSalary > 0.0) {
                        "Pago Fijo: ${formatMoney(effectiveSelectedAdmin.biweeklyFixedSalary)}/quinc."
                    } else {
                        "Pago Fijo: ${formatMoney(HrManagementEngine.resolveMonthlySalaryEquivalent(effectiveSelectedAdmin))}/mes"
                    }
                } else {
                    "Comisión: ${"%.1f".format(effectiveSelectedAdmin.commissionPct)}%"
                }

                // Selected Administrator Header Card
                item(key = "hr_admin_group_hdr_${effectiveSelectedAdmin.id}") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MidnightNavy,
                        border = BorderStroke(1.5.dp, BurnishedGold.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelectUser(effectiveSelectedAdmin) }
                            .testTag("hr_admin_group_header_${effectiveSelectedAdmin.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = effectiveSelectedAdmin.fullName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$adminPayLabel • ${if (effectiveSelectedAdmin.isExternalRental) "Externo" else "Interno"} • $adminBoothCount puesto(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGoldLight,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2
                                    )
                                    Text(
                                        text = "@${effectiveSelectedAdmin.username} • $declaredCountForSelected decl. / $assignedOnlyCountForSelected asig.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                color = BurnishedGold,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "$totalAdminUsersCount usu.",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredAdminUsers.isEmpty()) {
                    item(key = "hr_admin_group_empty_${effectiveSelectedAdmin.id}") {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Sin usuarios declarados ni asignados para ${effectiveSelectedAdmin.fullName} con la búsqueda actual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = filteredAdminUsers,
                        key = { "hr_admin_decl_user_${effectiveSelectedAdmin.id}_${it.id}" }
                    ) { u ->
                        val declaredBySelected = isDeclaredByAdmin(u, effectiveSelectedAdmin.id)
                        val assignedToSelected = isAssignedToAdmin(u, effectiveSelectedAdmin.id)
                        val creatorUser = usersById[u.createdByUserId]
                        val currentAssignedAdmin = adminsById[u.administratorId]

                        val relationBadge: Pair<String, Color> = when {
                            declaredBySelected && assignedToSelected -> "Declarado" to BurnishedGold
                            declaredBySelected -> "Declarado" to BurnishedGold
                            else -> "Asignado" to InfoBlue
                        }
                        val relationFooter = when {
                            declaredBySelected && assignedToSelected ->
                                "Declarado y asignado a ${effectiveSelectedAdmin.fullName}"
                            declaredBySelected ->
                                buildString {
                                    append("Declarado por ${effectiveSelectedAdmin.fullName}")
                                    if (currentAssignedAdmin != null && currentAssignedAdmin.id != effectiveSelectedAdmin.id) {
                                        append(" • Asig. a ${currentAssignedAdmin.fullName}")
                                    }
                                }
                            else ->
                                buildString {
                                    append("Asignado a ${effectiveSelectedAdmin.fullName}")
                                    if (creatorUser != null) {
                                        append(" • Por ${creatorUser.roleEnum.labelEs}: ${creatorUser.fullName}")
                                    }
                                }
                        }

                        HrUserListItemCard(
                            user = u,
                            booths = uiState.booths,
                            declaringAdminName = null,
                            adminRelationBadge = relationBadge,
                            adminRelationFooter = relationFooter,
                            timeZone = timeZone,
                            onClick = { onSelectUser(u) }
                        )
                    }
                }
            }
        }
    }
}
