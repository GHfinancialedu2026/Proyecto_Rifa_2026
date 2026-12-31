package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class AdminNominaSubmenu(
    val labelEs: String,
    val icon: ImageVector
) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard),
    PAYMENTS_DETAIL("Pagos y Detalle", Icons.Default.Payments),
    VERIFICATION("Verificación", Icons.Default.VerifiedUser)
}

private enum class AdminNominaStatusFilter(val labelEs: String) {
    ALL("Todos"),
    PENDING("Pendiente por pagar"),
    DISBURSED("Desembolsado"),
    OBSERVED("Con observación")
}

@Composable
fun AdminNominaScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val currentUser = uiState.currentUser ?: return
    val timeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val nowMs = uiState.serverClock.currentServerMillis()
    val todayKey = remember(nowMs, timeZone.id) {
        HrManagementEngine.dateKeyOf(nowMs, timeZone)
    }

    var selectedTab by remember { mutableStateOf(AdminNominaSubmenu.DASHBOARD) }
    var frequency by remember { mutableStateOf(HrPayrollFrequency.BIWEEKLY) }
    var startDateKey by remember {
        mutableStateOf(HrManagementEngine.dateKeyOf(nowMs - 14L * 86_400_000L, timeZone))
    }
    var endDateKey by remember { mutableStateOf(todayKey) }

    // Filters for Pagos y Detalle & Verificación
    var searchQuery by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf<UserRole?>(null) }
    var statusFilter by remember { mutableStateOf(AdminNominaStatusFilter.ALL) }

    // Active modals
    var sendingTargetRow by remember { mutableStateOf<AdminNominaEmployeeRow?>(null) }
    var inspectingDetailRow by remember { mutableStateOf<AdminNominaEmployeeRow?>(null) }
    var showPickUserToVerifyDialog by remember { mutableStateOf(false) }

    // Resolve all Fixed-Salary operational users (Sellers & Rotators) assigned to this Administrator
    val tenantUsers = remember(uiState.users, uiState.activeTenantId) {
        uiState.users.filter { it.tenantId == uiState.activeTenantId }
    }
    val adminBooths = remember(uiState.booths, uiState.activeTenantId, currentUser.id) {
        uiState.booths.filter { it.tenantId == uiState.activeTenantId && it.adminId == currentUser.id }
    }
    val adminBoothIds = remember(adminBooths) { adminBooths.map { it.id }.toSet() }
    val rotatorIdsOnAdminBooths = remember(uiState.scopedRotatorBoothAssignments, adminBoothIds) {
        uiState.scopedRotatorBoothAssignments
            .filter { it.status != RotatorBoothAssignmentEntity.STATUS_CANCELLED && it.boothId in adminBoothIds }
            .map { it.rotatorId }
            .toSet()
    }

    val assignedFixedUsers = remember(tenantUsers, adminBooths, adminBoothIds, rotatorIdsOnAdminBooths, currentUser.id, currentUser.role) {
        tenantUsers.filter { u ->
            u.isActive &&
                !u.isLiquidated &&
                u.compEnum == CompensationType.FIXED &&
                (u.roleEnum == UserRole.SELLER || u.roleEnum == UserRole.ROTATOR) &&
                (
                    if (currentUser.roleEnum == UserRole.ADMINISTRATOR) {
                        u.administratorId == currentUser.id ||
                            u.createdByUserId == currentUser.id ||
                            adminBooths.any { it.assignedSellerId == u.id } ||
                            (u.assignedBoothId.isNotBlank() && u.assignedBoothId in adminBoothIds) ||
                            (u.roleEnum == UserRole.ROTATOR && u.id in rotatorIdsOnAdminBooths)
                    } else {
                        true
                    }
                    )
        }.sortedBy { it.fullName.lowercase(Locale.ROOT) }
    }
    val assignedFixedUserIds = remember(assignedFixedUsers) { assignedFixedUsers.map { it.id }.toSet() }

    val parsedStart = remember(startDateKey, timeZone.id) {
        HrManagementEngine.parseDateKeyToStartMillis(startDateKey.trim(), timeZone)
    }
    val parsedEnd = remember(endDateKey, timeZone.id) {
        HrManagementEngine.parseDateKeyToEndMillis(endDateKey.trim(), timeZone)
    }
    val datesValid = parsedStart != null && parsedEnd != null && parsedStart <= parsedEnd
    val effectiveStartKey = if (datesValid) startDateKey.trim() else todayKey
    val effectiveEndKey = if (datesValid) endDateKey.trim() else todayKey

    val payrollComputation = remember(
        frequency,
        effectiveStartKey,
        effectiveEndKey,
        tenantUsers,
        uiState.booths,
        uiState.scopedDraws,
        uiState.scopedTickets,
        uiState.scopedSellerNonWorkedShifts,
        uiState.scopedSubstituteShifts,
        uiState.scopedLoans,
        uiState.scopedHrHolidays,
        uiState.scopedHrBenefitOverrides,
        uiState.scopedHrStaffAbsences,
        timeZone.id
    ) {
        HrManagementEngine.computePayrollRun(
            category = HrPayrollCategory.OPERATIONAL,
            frequency = frequency,
            startDateKey = effectiveStartKey,
            endDateKey = effectiveEndKey,
            users = tenantUsers,
            allBooths = uiState.booths,
            allDraws = uiState.scopedDraws,
            allTickets = uiState.scopedTickets,
            nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
            substituteShifts = uiState.scopedSubstituteShifts,
            internalLoans = uiState.scopedLoans,
            holidays = uiState.scopedHrHolidays,
            benefitOverrides = uiState.scopedHrBenefitOverrides,
            staffAbsences = uiState.scopedHrStaffAbsences,
            timeZone = timeZone
        )
    }

    val periodVerificationsByEmployeeId = remember(
        uiState.scopedAdminPayrollVerifications,
        effectiveStartKey,
        effectiveEndKey
    ) {
        uiState.scopedAdminPayrollVerifications
            .filter { it.periodStartDateKey == effectiveStartKey && it.periodEndDateKey == effectiveEndKey }
            .associateBy { it.employeeId }
    }

    val employeeRows = remember(payrollComputation, assignedFixedUserIds, periodVerificationsByEmployeeId) {
        payrollComputation.lines
            .filter { it.user.id in assignedFixedUserIds }
            .sortedBy { it.user.fullName.lowercase(Locale.ROOT) }
            .mapIndexed { idx, line ->
                AdminNominaEmployeeRow(
                    indexNumber = idx + 1,
                    line = line,
                    verification = periodVerificationsByEmployeeId[line.user.id]
                )
            }
    }

    // Dashboard Metrics
    val totalAssignedFixed = employeeRows.size
    val sellersCount = employeeRows.count { it.user.roleEnum == UserRole.SELLER }
    val rotatorsCount = employeeRows.count { it.user.roleEnum == UserRole.ROTATOR }

    val paidRows = remember(employeeRows) { employeeRows.filter { it.isDisbursed } }
    val unpaidRows = remember(employeeRows) { employeeRows.filter { !it.isDisbursed } }

    val pagosEfectuadosCount = paidRows.size
    val pagosEfectuadosAmount = remember(paidRows) { paidRows.sumOf { it.effectiveNetPay } }
    val pagosNoEfectuadosCount = unpaidRows.size
    val pagosNoEfectuadosAmount = remember(unpaidRows) { unpaidRows.sumOf { it.effectiveNetPay } }
    val totalPeriodPayroll = remember(employeeRows) { employeeRows.sumOf { it.effectiveNetPay } }

    // Total dinero desembolsado por Caja:
    // Sum of Caja operational payroll disbursements overlapping the period (from HR Payroll Runs)
    // and confirmed disbursements to assigned fixed-salary users.
    val cajaOperationalRunsTotal = remember(uiState.scopedHrPayrollRuns, effectiveStartKey, effectiveEndKey) {
        uiState.scopedHrPayrollRuns
            .filter {
                it.categoryEnum == HrPayrollCategory.OPERATIONAL &&
                    it.startDateKey <= effectiveEndKey &&
                    it.endDateKey >= effectiveStartKey
            }
            .sumOf { it.totalNetPayable }
    }
    val totalDisbursedByCaja = remember(cajaOperationalRunsTotal, pagosEfectuadosAmount) {
        if (cajaOperationalRunsTotal > 0.0) cajaOperationalRunsTotal else pagosEfectuadosAmount
    }

    val pendingVerificationBadge = unpaidRows.size

    val submenuItems = remember(pendingVerificationBadge) {
        AdminNominaSubmenu.entries.map { tab ->
            SubmenuNavItem(
                key = tab.name,
                label = tab.labelEs,
                icon = tab.icon,
                testTag = "admin_nomina_tab_${tab.name.lowercase(Locale.ROOT)}",
                badgeCount = if (tab == AdminNominaSubmenu.VERIFICATION) pendingVerificationBadge else 0
            )
        }
    }

    val dateTimeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    DockableSubmenuLayout(
        screenKey = "admin_nomina",
        screenTitle = "Nómina",
        items = submenuItems,
        selectedKey = selectedTab.name,
        onSelect = { key ->
            selectedTab = AdminNominaSubmenu.entries.firstOrNull { it.name == key } ?: AdminNominaSubmenu.DASHBOARD
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("admin_nomina_screen"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "admin_nomina_header") {
                SectionHeader(
                    title = "Nómina • Personal de Pago Fijo",
                    subtitle = "Control de pagos asignados, verificación con el vendedor y estado de desembolso."
                )
            }

            // Shared Period Selector Card
            item(key = "admin_nomina_period_bar") {
                AdminNominaPeriodSelectorCard(
                    frequency = frequency,
                    startDateKey = startDateKey,
                    endDateKey = endDateKey,
                    datesValid = datesValid,
                    periodLabel = payrollComputation.periodLabel,
                    onSelectFrequency = { newFreq ->
                        frequency = newFreq
                        val daysBack = when (newFreq) {
                            HrPayrollFrequency.WEEKLY -> 6L
                            HrPayrollFrequency.BIWEEKLY -> 14L
                            HrPayrollFrequency.MONTHLY -> 29L
                        }
                        startDateKey = HrManagementEngine.dateKeyOf(nowMs - daysBack * 86_400_000L, timeZone)
                        endDateKey = todayKey
                    },
                    onStartDateChange = { startDateKey = it },
                    onEndDateChange = { endDateKey = it }
                )
            }

            when (selectedTab) {
                AdminNominaSubmenu.DASHBOARD -> {
                    // 4 Executive KPI Cards with Representative Icons
                    item(key = "admin_nomina_dashboard_kpis") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AdminNominaKpiCard(
                                    title = "Usuarios Pago Fijo",
                                    value = "$totalAssignedFixed",
                                    subtitle = "$sellersCount Vendedor(es) • $rotatorsCount Rotador(es)",
                                    icon = Icons.Default.Groups,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_nomina_kpi_assigned_users")
                                )
                                AdminNominaKpiCard(
                                    title = "Desembolsado por Caja",
                                    value = formatMoney(totalDisbursedByCaja),
                                    subtitle = "Planilla: ${formatMoney(totalPeriodPayroll)}",
                                    icon = Icons.Default.AccountBalance,
                                    accentColor = ImperialTeal,
                                    isMonoValue = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_nomina_kpi_caja_disbursed")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AdminNominaKpiCard(
                                    title = "Pagos Efectuados",
                                    value = "$pagosEfectuadosCount",
                                    subtitle = "Confirmado: ${formatMoney(pagosEfectuadosAmount)}",
                                    icon = Icons.Default.CheckCircle,
                                    accentColor = ActionCreateGreen,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_nomina_kpi_paid")
                                )
                                AdminNominaKpiCard(
                                    title = "Aún No Efectuados",
                                    value = "$pagosNoEfectuadosCount",
                                    subtitle = "Pendiente: ${formatMoney(pagosNoEfectuadosAmount)}",
                                    icon = Icons.Default.PendingActions,
                                    accentColor = Color(0xFFD97706),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_nomina_kpi_unpaid")
                                )
                            }
                        }
                    }

                    // List Header: #, Nombre del Vendedor, Tipo, Cantidad de Pago + Enviar Mensaje
                    item(key = "admin_nomina_dashboard_list_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lista de Personal con Pago Fijo (${employeeRows.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "# • Nombre del Vendedor • Tipo • Cantidad de Pago • Verificación",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (unpaidRows.isNotEmpty()) {
                                TextButton(
                                    onClick = { selectedTab = AdminNominaSubmenu.VERIFICATION },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_nomina_go_verification_btn")
                                ) {
                                    Text("Verificación", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (employeeRows.isEmpty()) {
                        item(key = "admin_nomina_empty_dashboard") {
                            AdminNominaEmptyCard(
                                message = "No hay vendedores ni rotadores activos con Pago Fijo asignados a este Administrador."
                            )
                        }
                    } else {
                        items(employeeRows, key = { "dash_${it.user.id}" }) { row ->
                            AdminNominaDashboardListRowCard(
                                row = row,
                                onInspectDetail = { inspectingDetailRow = row },
                                onSendMessage = { sendingTargetRow = row }
                            )
                        }
                    }
                }

                AdminNominaSubmenu.PAYMENTS_DETAIL -> {
                    item(key = "admin_nomina_detail_filters") {
                        AdminNominaFilterPanel(
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            roleFilter = roleFilter,
                            onRoleFilterChange = { roleFilter = it },
                            statusFilter = statusFilter,
                            onStatusFilterChange = { statusFilter = it }
                        )
                    }

                    val filteredDetailRows = employeeRows.filter { row ->
                        val matchesQuery = searchQuery.isBlank() ||
                            row.user.fullName.contains(searchQuery, ignoreCase = true) ||
                            row.user.username.contains(searchQuery, ignoreCase = true) ||
                            row.line.boothLabel.contains(searchQuery, ignoreCase = true)
                        val matchesRole = roleFilter == null || row.user.roleEnum == roleFilter
                        val matchesStatus = when (statusFilter) {
                            AdminNominaStatusFilter.ALL -> true
                            AdminNominaStatusFilter.PENDING -> !row.isDisbursed
                            AdminNominaStatusFilter.DISBURSED -> row.isDisbursed
                            AdminNominaStatusFilter.OBSERVED -> row.hasObservation
                        }
                        matchesQuery && matchesRole && matchesStatus
                    }

                    if (filteredDetailRows.isEmpty()) {
                        item(key = "admin_nomina_detail_empty") {
                            AdminNominaEmptyCard(
                                message = "No se encontraron usuarios con Pago Fijo que coincidan con el filtro seleccionado."
                            )
                        }
                    } else {
                        items(filteredDetailRows, key = { "detail_${it.user.id}" }) { row ->
                            AdminNominaDetailedPaymentCard(
                                row = row,
                                periodLabel = payrollComputation.periodLabel,
                                onInspectDetail = { inspectingDetailRow = row },
                                onSendMessage = { sendingTargetRow = row }
                            )
                        }
                    }
                }

                AdminNominaSubmenu.VERIFICATION -> {
                    item(key = "admin_nomina_verification_actions") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Verificación de Pagos con Vendedores y Rotadores",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Envía el detalle de pago a cada colaborador. Mientras no confirme el dato, aparecerá en Pendiente por pagar; al confirmar, se actualizará a Desembolsado.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { showPickUserToVerifyDialog = true },
                                        enabled = unpaidRows.isNotEmpty(),
                                        colors = createActionButtonColors(),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_nomina_new_verification_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Nueva Verificación", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            unpaidRows.forEach { row ->
                                                viewModel.sendAdminPayrollVerificationMessage(
                                                    employee = row.user,
                                                    boothLabel = row.line.boothLabel,
                                                    frequency = frequency,
                                                    periodStartDateKey = effectiveStartKey,
                                                    periodEndDateKey = effectiveEndKey,
                                                    periodLabel = payrollComputation.periodLabel,
                                                    workedDrawsCount = row.line.workedDrawsCount,
                                                    nonWorkedDrawsCount = row.line.nonWorkedDrawsCount,
                                                    grossSalary = row.line.grossSalaryOrCommission,
                                                    holidayBonus = row.line.holidayBonus,
                                                    nonWorkedDeductions = row.line.nonWorkedDeductions,
                                                    loanDeduction = row.line.loanDeduction,
                                                    netPayAmount = row.line.netPayable,
                                                    detailBreakdown = buildAdminNominaBreakdownText(
                                                        line = row.line,
                                                        periodLabel = payrollComputation.periodLabel,
                                                        frequency = frequency
                                                    ),
                                                    adminMessageNote = "Verifica el detalle de tu pago del periodo ${payrollComputation.periodLabel} y confirma si el monto está correcto."
                                                )
                                            }
                                        },
                                        enabled = unpaidRows.isNotEmpty(),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_nomina_send_all_pending_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Enviar a Pendientes (${unpaidRows.size})", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AdminNominaStatusFilter.entries.forEach { f ->
                                        FilterChip(
                                            selected = statusFilter == f,
                                            onClick = { statusFilter = f },
                                            label = { Text(f.labelEs, fontWeight = FontWeight.SemiBold) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_nomina_verif_filter_${f.name.lowercase(Locale.ROOT)}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val allAdminVerifs = uiState.scopedAdminPayrollVerifications.filter { v ->
                        when (statusFilter) {
                            AdminNominaStatusFilter.ALL -> true
                            AdminNominaStatusFilter.PENDING -> !v.isDisbursed
                            AdminNominaStatusFilter.DISBURSED -> v.isDisbursed
                            AdminNominaStatusFilter.OBSERVED -> v.statusEnum == AdminPayrollVerificationStatus.OBSERVATION_REPORTED
                        }
                    }

                    if (allAdminVerifs.isEmpty()) {
                        item(key = "admin_nomina_verif_empty") {
                            AdminNominaEmptyCard(
                                message = "Aún no hay mensajes de verificación registrados para el filtro seleccionado. Usa \"+ Nueva Verificación\" o el botón de cada vendedor en el Dashboard."
                            )
                        }
                    } else {
                        items(allAdminVerifs, key = { "verif_${it.id}" }) { verif ->
                            val matchingRow = employeeRows.firstOrNull { it.user.id == verif.employeeId }
                            AdminNominaVerificationHistoryCard(
                                verif = verif,
                                dateTimeFmt = dateTimeFmt,
                                canResend = !verif.isDisbursed && matchingRow != null,
                                onResend = { matchingRow?.let { sendingTargetRow = it } }
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal 1: Send / Resend Verification Message to Seller/Rotator
    sendingTargetRow?.let { target ->
        AdminNominaSendVerificationDialog(
            row = target,
            frequency = frequency,
            periodLabel = payrollComputation.periodLabel,
            onDismiss = { sendingTargetRow = null },
            onConfirmSend = { customNote ->
                viewModel.sendAdminPayrollVerificationMessage(
                    employee = target.user,
                    boothLabel = target.line.boothLabel,
                    frequency = frequency,
                    periodStartDateKey = effectiveStartKey,
                    periodEndDateKey = effectiveEndKey,
                    periodLabel = payrollComputation.periodLabel,
                    workedDrawsCount = target.line.workedDrawsCount,
                    nonWorkedDrawsCount = target.line.nonWorkedDrawsCount,
                    grossSalary = target.line.grossSalaryOrCommission,
                    holidayBonus = target.line.holidayBonus,
                    nonWorkedDeductions = target.line.nonWorkedDeductions,
                    loanDeduction = target.line.loanDeduction,
                    netPayAmount = target.line.netPayable,
                    detailBreakdown = buildAdminNominaBreakdownText(
                        line = target.line,
                        periodLabel = payrollComputation.periodLabel,
                        frequency = frequency
                    ),
                    adminMessageNote = customNote,
                    onSent = { sendingTargetRow = null }
                )
            }
        )
    }

    // Modal 2: Full Employee Payment Detail
    inspectingDetailRow?.let { target ->
        AdminNominaEmployeeDetailDialog(
            row = target,
            frequency = frequency,
            periodLabel = payrollComputation.periodLabel,
            timeZone = timeZone,
            onDismiss = { inspectingDetailRow = null },
            onSendVerification = { sendingTargetRow = target }
        )
    }

    // Modal 3: Pick Pending User to Send New Verification Message
    if (showPickUserToVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showPickUserToVerifyDialog = false },
            modifier = Modifier.testTag("admin_nomina_pick_user_dialog"),
            title = {
                Text(
                    text = "Seleccionar Usuario Pendiente",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    unpaidRows.forEach { row ->
                        Surface(
                            onClick = {
                                showPickUserToVerifyDialog = false
                                sendingTargetRow = row
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("admin_nomina_pick_user_${row.user.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${row.indexNumber}. ${row.user.fullName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${row.roleTypeLabel} • ${row.line.boothLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = formatMoney(row.line.netPayable),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showPickUserToVerifyDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cerrar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun AdminNominaPeriodSelectorCard(
    frequency: HrPayrollFrequency,
    startDateKey: String,
    endDateKey: String,
    datesValid: Boolean,
    periodLabel: String,
    onSelectFrequency: (HrPayrollFrequency) -> Unit,
    onStartDateChange: (String) -> Unit,
    onEndDateChange: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_nomina_period_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Default.DateRange,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Periodo de Nómina: $periodLabel",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HrPayrollFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = frequency == freq,
                        onClick = { onSelectFrequency(freq) },
                        label = { Text(freq.labelEs, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_nomina_freq_${freq.name.lowercase(Locale.ROOT)}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = startDateKey,
                    onValueChange = onStartDateChange,
                    label = { Text("Inicio (AAAA-MM-DD)") },
                    singleLine = true,
                    isError = !datesValid,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_nomina_start_date_input")
                )
                OutlinedTextField(
                    value = endDateKey,
                    onValueChange = onEndDateChange,
                    label = { Text("Fin (AAAA-MM-DD)") },
                    singleLine = true,
                    isError = !datesValid,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_nomina_end_date_input")
                )
            }
        }
    }
}

@Composable
private fun AdminNominaKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    isMonoValue: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.35f)),
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = if (isMonoValue) JetBrainsMonoFontFamily else MaterialTheme.typography.titleLarge.fontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminNominaDashboardListRowCard(
    row: AdminNominaEmployeeRow,
    onInspectDetail: () -> Unit,
    onSendMessage: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val statusColor = when {
        row.isDisbursed -> ActionCreateGreen
        row.hasObservation -> RiskRed
        else -> Color(0xFFD97706)
    }
    val roleBadgeColor = if (row.user.roleEnum == UserRole.ROTATOR) ImperialTeal else scheme.primary

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(
            width = if (row.isDisbursed) 1.2.dp else 1.dp,
            color = if (row.isDisbursed) ActionCreateGreen.copy(alpha = 0.45f) else scheme.outlineVariant
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspectDetail)
            .testTag("admin_nomina_dash_row_${row.user.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Number (#)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scheme.primaryContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "#${row.indexNumber}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimaryContainer
                        )
                    }
                }

                // Nombre del Vendedor + Tipo
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = row.user.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = roleBadgeColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = row.roleTypeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = roleBadgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = row.line.boothLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Cantidad de Pago
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMoney(row.effectiveNetPay),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (row.isDisbursed) ActionCreateGreen else scheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (row.isDisbursed) "Desembolsado" else "Pendiente por pagar",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (row.hasObservation && !row.verification?.sellerConfirmationNote.isNullOrBlank()) {
                Surface(
                    color = RiskRed.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Observación: ${row.verification?.sellerConfirmationNote.orEmpty()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskRed,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onInspectDetail,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_nomina_row_detail_btn_${row.user.id}")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver Detalle", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                if (row.isDisbursed) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ActionCreateGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ActionCreateGreen.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Desembolsado",
                                tint = ActionCreateGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Confirmado",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = ActionCreateGreen
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onSendMessage,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_nomina_send_msg_btn_${row.user.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (row.verification != null) "Reenviar Mensaje" else "Enviar Mensaje",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminNominaDetailedPaymentCard(
    row: AdminNominaEmployeeRow,
    periodLabel: String,
    onInspectDetail: () -> Unit,
    onSendMessage: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val statusColor = if (row.isDisbursed) ActionCreateGreen else Color(0xFFD97706)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_nomina_detail_card_${row.user.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${row.indexNumber} • ${row.user.fullName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${row.roleTypeLabel} • ${row.line.boothLabel} • ${row.user.compensationDisplayLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (row.isDisbursed) "Desembolsado" else "Pendiente por pagar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = scheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    NominaDetailKeyValueRow("Periodo", periodLabel)
                    NominaDetailKeyValueRow("Turnos laborados / ausencias", "${row.line.workedDrawsCount} / ${row.line.nonWorkedDrawsCount}")
                    NominaDetailKeyValueRow("Salario devengado", formatMoney(row.line.grossSalaryOrCommission), isMono = true)
                    if (row.line.holidayBonus > 0.0) {
                        NominaDetailKeyValueRow("Pago feriados", "+${formatMoney(row.line.holidayBonus)}", isMono = true, valueColor = ActionCreateGreen)
                    }
                    if (row.line.nonWorkedDeductions > 0.0) {
                        NominaDetailKeyValueRow("Deducciones no laborados", "-${formatMoney(row.line.nonWorkedDeductions)}", isMono = true, valueColor = RiskRed)
                    }
                    if (row.line.loanDeduction > 0.0) {
                        NominaDetailKeyValueRow("Deducción préstamo", "-${formatMoney(row.line.loanDeduction)}", isMono = true, valueColor = RiskRed)
                    }
                    HorizontalDivider(color = scheme.outlineVariant)
                    NominaDetailKeyValueRow(
                        label = "Total Neto a Pagar",
                        value = formatMoney(row.effectiveNetPay),
                        isMono = true,
                        bold = true,
                        valueColor = if (row.isDisbursed) ActionCreateGreen else scheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onInspectDetail,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Detalle", fontWeight = FontWeight.Bold)
                }
                if (!row.isDisbursed) {
                    Button(
                        onClick = onSendMessage,
                        colors = createActionButtonColors(),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_nomina_detail_send_msg_${row.user.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (row.verification != null) "Reenviar Verificación" else "Enviar Verificación", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminNominaVerificationHistoryCard(
    verif: AdminPayrollVerificationEntity,
    dateTimeFmt: SimpleDateFormat,
    canResend: Boolean,
    onResend: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val statusColor = when (verif.statusEnum) {
        AdminPayrollVerificationStatus.DISBURSED -> ActionCreateGreen
        AdminPayrollVerificationStatus.OBSERVATION_REPORTED -> RiskRed
        AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION -> Color(0xFFD97706)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_nomina_verif_card_${verif.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = verif.employeeName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${if (verif.employeeRoleEnum == UserRole.ROTATOR) "Rotador" else "Vendedor"} • ${verif.folioNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatMoney(verif.netPayAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = statusColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = verif.statusEnum.labelEs,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = verif.periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }

            Text(
                text = "Enviado: ${dateTimeFmt.format(Date(verif.createdAt))}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )

            if (verif.isDisbursed && verif.sellerConfirmedAt > 0L) {
                Text(
                    text = "Confirmado por el colaborador: ${dateTimeFmt.format(Date(verif.sellerConfirmedAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ActionCreateGreen
                )
            }

            if (verif.sellerConfirmationNote.isNotBlank()) {
                Surface(
                    color = if (verif.isDisbursed) ActionCreateGreen.copy(alpha = 0.08f) else RiskRed.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${if (verif.isDisbursed) "Nota de confirmación" else "Observación reportada"}: ${verif.sellerConfirmationNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (verif.isDisbursed) scheme.onSurface else RiskRed,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            if (canResend) {
                Button(
                    onClick = onResend,
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_nomina_verif_resend_${verif.id}")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Actualizar y Reenviar Verificación", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AdminNominaFilterPanel(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    roleFilter: UserRole?,
    onRoleFilterChange: (UserRole?) -> Unit,
    statusFilter: AdminNominaStatusFilter,
    onStatusFilterChange: (AdminNominaStatusFilter) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar por nombre, usuario o puesto...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_nomina_search_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = roleFilter == null,
                    onClick = { onRoleFilterChange(null) },
                    label = { Text("Todos") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = roleFilter == UserRole.SELLER,
                    onClick = { onRoleFilterChange(UserRole.SELLER) },
                    label = { Text("Vendedor") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = roleFilter == UserRole.ROTATOR,
                    onClick = { onRoleFilterChange(UserRole.ROTATOR) },
                    label = { Text("Rotador") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                AdminNominaStatusFilter.entries.filter { it != AdminNominaStatusFilter.ALL }.forEach { f ->
                    FilterChip(
                        selected = statusFilter == f,
                        onClick = {
                            onStatusFilterChange(if (statusFilter == f) AdminNominaStatusFilter.ALL else f)
                        },
                        label = { Text(f.labelEs) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminNominaEmptyCard(message: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Payments,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
