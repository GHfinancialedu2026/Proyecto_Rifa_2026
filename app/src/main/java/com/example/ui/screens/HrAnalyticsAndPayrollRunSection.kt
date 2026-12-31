package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrPayrollRunComputation
import com.example.data.repository.HrUserAnalyticsRow
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.Locale
import java.util.TimeZone

/**
 * HR -> Análisis de Usuarios (Promedio de venta, asistencia %, y ganancia neta por intervalo de fechas).
 */
fun LazyListScope.hrUserAnalyticsItems(
    uiState: MainUiState,
    startDateKey: String,
    onStartDateChange: (String) -> Unit,
    endDateKey: String,
    onEndDateChange: (String) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    roleFilter: UserRole?,
    onRoleFilterChange: (UserRole?) -> Unit,
    timeZone: TimeZone,
    serverNowMillis: Long
) {
    val parsedStart = HrManagementEngine.parseDateKeyToStartMillis(startDateKey.trim(), timeZone)
    val parsedEnd = HrManagementEngine.parseDateKeyToEndMillis(endDateKey.trim(), timeZone)
    val safeStart = parsedStart ?: (serverNowMillis - 30L * 86_400_000L)
    val safeEnd = parsedEnd ?: serverNowMillis

    val candidateUsers = uiState.scopedUsers.filter { u ->
        !u.isLiquidated &&
            u.roleEnum != UserRole.OWNER &&
            (roleFilter == null || u.roleEnum == roleFilter) &&
            (searchQuery.isBlank() ||
                u.fullName.contains(searchQuery, ignoreCase = true) ||
                u.username.contains(searchQuery, ignoreCase = true) ||
                u.assignedBoothName.contains(searchQuery, ignoreCase = true))
    }

    val rows: List<HrUserAnalyticsRow> = HrManagementEngine.buildUserAnalytics(
        users = candidateUsers,
        allBooths = uiState.booths,
        allDraws = uiState.scopedDraws,
        allTickets = uiState.scopedTickets,
        winningNumberSales = uiState.scopedWinningNumberSales,
        attendanceLogs = uiState.scopedAttendanceLogs,
        nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
        substituteShifts = uiState.scopedSubstituteShifts,
        internalLoans = uiState.scopedLoans,
        holidays = uiState.scopedHrHolidays,
        benefitOverrides = uiState.scopedHrBenefitOverrides,
        startMillis = safeStart,
        endMillis = safeEnd,
        timeZone = timeZone
    )

    val totalTeamSales = rows.sumOf { it.totalSales }
    val totalTeamProfit = rows.sumOf { it.netProfitGenerated }
    val avgTeamAttendance = if (rows.isNotEmpty()) rows.map { it.attendancePct }.average() else 0.0
    val totalWorkedDraws = rows.sumOf { it.workedDrawsCount }
    val teamAvgSalePerDraw = if (totalWorkedDraws > 0) totalTeamSales / totalWorkedDraws else 0.0

    item(key = "hr_analytics_header") {
        SectionHeader(
            title = "Análisis de Rendimiento de Usuarios",
            subtitle = "Evalúe promedio de venta, asistencia real y ganancia neta generada por intervalo de fechas"
        )
    }

    item(key = "hr_analytics_controls") {
        SystemTitledPanel(
            title = "Intervalo de Fechas y Filtros",
            subtitle = "Seleccione un rango rápido o elija fechas exactas en el calendario",
            icon = Icons.Default.Analytics,
            headerColor = InfoBlue,
            bodyPadding = PaddingValues(12.dp),
            bodySpacing = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
                val presets = listOf(
                    "Hoy" to (todayKey to todayKey),
                    "7 días" to (HrManagementEngine.dateKeyOf(serverNowMillis - 6L * 86_400_000L, timeZone) to todayKey),
                    "15 días" to (HrManagementEngine.dateKeyOf(serverNowMillis - 14L * 86_400_000L, timeZone) to todayKey),
                    "30 días" to (HrManagementEngine.dateKeyOf(serverNowMillis - 29L * 86_400_000L, timeZone) to todayKey),
                    "Año ${HrManagementEngine.yearOf(serverNowMillis, timeZone)}" to ("${HrManagementEngine.yearOf(serverNowMillis, timeZone)}-01-01" to todayKey)
                )
                presets.forEach { (label, range) ->
                    val isSelected = startDateKey == range.first && endDateKey == range.second
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onStartDateChange(range.first)
                            onEndDateChange(range.second)
                        },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            SystemDateRangeCalendarRow(
                startDateKey = startDateKey,
                endDateKey = endDateKey,
                onStartDateSelected = onStartDateChange,
                onEndDateSelected = onEndDateChange,
                timeZone = timeZone,
                startTestTag = "hr_analytics_start_input",
                endTestTag = "hr_analytics_end_input"
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                label = { Text("Buscar colaborador o puesto") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_analytics_search_input")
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
                    label = { Text("Todos los tipos") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                UserRole.entries.filter { it != UserRole.OWNER }.forEach { role ->
                    FilterChip(
                        selected = roleFilter == role,
                        onClick = { onRoleFilterChange(if (roleFilter == role) null else role) },
                        label = { Text(role.labelEs) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }

    // Team summary KPIs
    item(key = "hr_analytics_kpis") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMetricCard(
                    title = "Ventas en Rango",
                    value = formatMoney(totalTeamSales),
                    subtitle = "Prom/Sorteo: ${formatMoney(teamAvgSalePerDraw)}",
                    icon = Icons.Default.TrendingUp,
                    accentColor = InfoBlue,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = "Ganancia Neta",
                    value = formatMoney(totalTeamProfit),
                    subtitle = "Asistencia media: ${String.format(Locale.US, "%.0f", avgTeamAttendance)}%",
                    icon = Icons.Default.AccountBalanceWallet,
                    accentColor = if (totalTeamProfit >= 0.0) RiskGreen else RiskRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (rows.isEmpty()) {
        item(key = "hr_analytics_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No hay colaboradores que coincidan con el filtro seleccionado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(rows, key = { it.user.id }) { row ->
            val profitColor = if (row.netProfitGenerated >= 0.0) RiskGreen else RiskRed
            val attColor = when {
                row.attendancePct >= 90.0 -> RiskGreen
                row.attendancePct >= 75.0 -> RiskAmber
                else -> RiskRed
            }

            SystemTitledPanel(
                title = "${row.user.fullName} • ${row.user.roleEnum.labelEs}",
                subtitle = "${row.user.compEnum.labelEs} • Puesto: ${row.boothLabel}",
                icon = Icons.Default.Insights,
                headerColor = profitColor,
                bodyPadding = PaddingValues(12.dp),
                bodySpacing = 6.dp,
                headerTrailing = { onHdr ->
                    Surface(
                        color = onHdr.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, onHdr.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Asist. ${String.format(Locale.US, "%.0f", row.attendancePct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = onHdr,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            ) {
                val isShiftRole = row.user.roleEnum.isStandardSeller
                val isNetFixedStaff = !isShiftRole && row.user.compEnum == CompensationType.FIXED
                if (isNetFixedStaff) {
                    val netMonthly = HrManagementEngine.resolveMonthlySalaryEquivalent(row.user)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = InfoBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("Salario Neto Mensual", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatMoney(netMonthly),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = InfoBlue
                                )
                            }
                        }
                        Surface(
                            color = BurnishedGold.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("Devengado Periodo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatMoney(row.userGeneratedPay),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BurnishedGold
                                )
                            }
                        }
                    }
                    HrKeyValueRow(
                        label = "Asistencia biométrica en periodo",
                        value = "${row.biometricCheckInsCount} registro(s) • Salario neto (no por sorteo)",
                        valueColor = attColor
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = InfoBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("Prom. Venta/Sorteo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatMoney(row.averageSalePerDraw),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = InfoBlue
                                )
                            }
                        }
                        Surface(
                            color = BurnishedGold.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("Prom. Venta/Día", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatMoney(row.averageSalePerDay),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BurnishedGold
                                )
                            }
                        }
                    }

                    HrKeyValueRow(
                        label = "Asistencia en periodo",
                        value = if (row.user.compEnum == CompensationType.FIXED) {
                            "${String.format(Locale.US, "%.0f", row.attendancePct)}% (${row.workedDrawsCount} turnos trab. / ${row.nonWorkedDrawsCount} faltas • ${row.activeDaysCount} días • ${row.biometricCheckInsCount} biom.)"
                        } else {
                            "${row.activeDaysCount} días con venta • ${row.biometricCheckInsCount} biom."
                        },
                        valueColor = attColor
                    )
                    HrKeyValueRow("Ventas totales en intervalo", formatMoney(row.totalSales))
                    HrKeyValueRow("Premios pagados en intervalo", "-${formatMoney(row.totalPrizesInPeriod)}", valueColor = RiskAmber)
                    HrKeyValueRow("Pago generado al colaborador", "-${formatMoney(row.userGeneratedPay)}")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    HrKeyValueRow(
                        label = "GANANCIA NETA GENERADA",
                        value = formatMoney(row.netProfitGenerated),
                        valueColor = profitColor
                    )
                }
            }
        }
    }
}

