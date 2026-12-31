package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.TimeZone

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow

/**
 * HR -> Historial de Ingresos por Año + Acumulación Proporcional de Prestaciones + Acceso a Editar Aguinaldo/Vacaciones.
 */
fun LazyListScope.hrIncomeAndBenefitsItems(
    uiState: MainUiState,
    actor: UserEntity,
    selectedUserId: String,
    onSelectUserId: (String) -> Unit,
    selectedYear: Int,
    onSelectYear: (Int) -> Unit,
    timeZone: TimeZone,
    serverNowMillis: Long,
    onEditBenefitsForUser: (UserEntity) -> Unit
) {
    val activeUsers = uiState.scopedUsers.filter { !it.isLiquidated }
    val selectedUser = activeUsers.firstOrNull { it.id == selectedUserId } ?: activeUsers.firstOrNull()
    val currentYear = HrManagementEngine.yearOf(serverNowMillis, timeZone)
    val availableYears = ((currentYear - 3)..(currentYear + 1)).toList().reversed()
    val canEdit = actor.roleEnum == UserRole.HR || actor.roleEnum.isExecutive

    item(key = "hr_income_header") {
        SectionHeader(
            title = "Ingresos y Prestaciones",
            subtitle = "Historial anual, acumulado proporcional (Aguinaldo, Vacaciones, Indemnización) y pago generado a la fecha",
            action = {
                if (canEdit && selectedUser != null) {
                    Button(
                        onClick = { onEditBenefitsForUser(selectedUser) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hr_income_edit_benefits_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Aguin./Vac.")
                    }
                }
            }
        )
    }

    if (selectedUser == null) {
        item(key = "hr_income_no_users") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text("No hay usuarios activos disponibles.", modifier = Modifier.padding(16.dp))
            }
        }
        return
    }

    // Compact, well-proportioned selector panel (Colaborador + Año only; no Mes filter)
    item(key = "hr_income_selectors") {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_income_selectors_card")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Año:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableYears.forEach { yr ->
                            FilterChip(
                                selected = yr == selectedYear,
                                onClick = { onSelectYear(yr) },
                                label = { Text("$yr", fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_income_year_$yr")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Colaborador (${activeUsers.size}):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeUsers.forEach { u ->
                            FilterChip(
                                selected = u.id == selectedUser.id,
                                onClick = { onSelectUserId(u.id) },
                                label = {
                                    Text(
                                        text = "${u.fullName} (${if (u.compEnum == CompensationType.FIXED) "Fijo" else "Com."})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_income_user_${u.id}")
                            )
                        }
                    }
                }
            }
        }
    }

    val liveSnapshot = HrManagementEngine.computeUserEarningsAndShiftsToDate(
        user = selectedUser,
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
        timeZone = timeZone
    )

    val monthlyRows = HrManagementEngine.buildMonthlyIncomeBenefitsHistory(
        user = selectedUser,
        year = selectedYear,
        monthFilter = null,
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
        serverNowMillis = serverNowMillis,
        timeZone = timeZone
    )

    val isFixedShiftWorker = selectedUser.roleEnum.isStandardSeller && selectedUser.compEnum == CompensationType.FIXED

    // Executive Live Summary Panel with spacious KPI grid & 3-column benefits strip
    item(key = "hr_income_live_summary") {
        val scheme = MaterialTheme.colorScheme
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surface,
            border = BorderStroke(1.2.dp, scheme.primary.copy(alpha = 0.35f)),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_income_live_summary_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = selectedUser.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedUser.roleEnum.labelEs} • Antigüedad: ${HrManagementEngine.formatSeniorityLabel(liveSnapshot.seniorityDays)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = scheme.primaryContainer
                    ) {
                        Text(
                            text = if (selectedUser.compEnum == CompensationType.FIXED) "Pago Fijo" else "Comisión",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // 2 Primary Financial KPI Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HrIncomeHeadlineKpiTile(
                        title = "Pago Generado",
                        value = formatMoney(liveSnapshot.totalPayGeneratedToDate),
                        subtitle = when {
                            isFixedShiftWorker -> "${liveSnapshot.workedDraws.size} turnos laborados"
                            selectedUser.compEnum == CompensationType.FIXED -> "Salario neto devengado"
                            else -> "Comisión por ventas"
                        },
                        icon = Icons.Default.Payments,
                        accentColor = ActionCreateGreen,
                        modifier = Modifier.weight(1f)
                    )
                    HrIncomeHeadlineKpiTile(
                        title = "Prestaciones Hoy",
                        value = formatMoney(liveSnapshot.totalBenefitsAccumulatedToDate),
                        subtitle = if (liveSnapshot.hasManualBenefitOverride) "Con ajuste manual" else "Proporcional ley",
                        icon = Icons.Default.Savings,
                        accentColor = ImperialTeal,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 3-Column Proportional Benefits Breakdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HrIncomeMiniMetricTile(
                        label = if (liveSnapshot.hasManualBenefitOverride) "Aguinaldo*" else "Aguinaldo",
                        value = formatMoney(liveSnapshot.effectiveAguinaldo),
                        accentColor = scheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    HrIncomeMiniMetricTile(
                        label = if (liveSnapshot.hasManualBenefitOverride) "Vacaciones*" else "Vacaciones",
                        value = formatMoney(liveSnapshot.effectiveVacaciones),
                        accentColor = ImperialTeal,
                        modifier = Modifier.weight(1f)
                    )
                    HrIncomeMiniMetricTile(
                        label = "Indemnización",
                        value = formatMoney(liveSnapshot.calculatedIndemnizacion),
                        accentColor = BurnishedGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Secondary Highlights: Holidays & Non-Worked Shifts
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = scheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HrKeyValueRow(
                            label = "Feriados aplicados (${liveSnapshot.appliedHolidays.size})",
                            value = formatMoney(liveSnapshot.totalHolidayPayGenerated),
                            valueColor = ActionCreateGreen
                        )
                        if (isFixedShiftWorker) {
                            HrKeyValueRow(
                                label = "Turnos no trabajados (${liveSnapshot.nonWorkedDrawsWithSales.size})",
                                value = "-${formatMoney(liveSnapshot.totalNonWorkedDeductions)}",
                                valueColor = if (liveSnapshot.nonWorkedDrawsWithSales.isNotEmpty()) RiskRed else scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (monthlyRows.isEmpty()) {
        item(key = "hr_income_empty_rows") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sin movimientos registrados para ${selectedUser.fullName} en el año $selectedYear.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        item(key = "hr_income_months_header") {
            Text(
                text = "Desglose Mensual $selectedYear (${monthlyRows.size} mes(es))",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(monthlyRows, key = { "hr_month_${it.year}_${it.month}" }) { row ->
            val scheme = MaterialTheme.colorScheme
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outlineVariant),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_income_month_card_${row.year}_${row.month}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header: Month/Year + Net Pay
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = scheme.primaryContainer
                            ) {
                                Text(
                                    text = row.monthLabelEs,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = scheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "${row.year}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Pago Neto",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                            Text(
                                text = formatMoney(row.netGeneratedPay),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = ActionCreateGreen
                            )
                        }
                    }

                    // Activity Summary Pills
                    when {
                        isFixedShiftWorker -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HrIncomeMiniMetricTile(
                                    label = "Turnos Trab.",
                                    value = "${row.workedDrawsCount}",
                                    accentColor = scheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                HrIncomeMiniMetricTile(
                                    label = "No Trab.",
                                    value = "${row.nonWorkedDrawsCount}",
                                    accentColor = if (row.nonWorkedDrawsCount > 0) RiskRed else scheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                HrIncomeMiniMetricTile(
                                    label = "Ventas",
                                    value = formatMoney(row.salesAmount),
                                    accentColor = ImperialTeal,
                                    modifier = Modifier.weight(1.25f)
                                )
                            }
                        }
                        selectedUser.compEnum == CompensationType.FIXED -> {
                            Text(
                                text = "Salario neto mensual proporcional devengado",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            HrKeyValueRow(
                                label = "Comisión generada • Ventas del mes",
                                value = formatMoney(row.salesAmount),
                                valueColor = ImperialTeal
                            )
                        }
                    }

                    if (row.holidayPay > 0.0 || (isFixedShiftWorker && row.nonWorkedDeductions > 0.0)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (row.holidayPay > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ActionCreateGreen.copy(alpha = 0.10f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Feriados: +${formatMoney(row.holidayPay)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = ActionCreateGreen,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (isFixedShiftWorker && row.nonWorkedDeductions > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RiskRed.copy(alpha = 0.10f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Ausencias: -${formatMoney(row.nonWorkedDeductions)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = scheme.outlineVariant)

                    // Structured 3-Column Proportional Accruals
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Proporcional del Mes",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HrIncomeMiniMetricTile(
                                label = "Aguinaldo",
                                value = formatMoney(row.monthlyAguinaldoAccrual),
                                accentColor = scheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            HrIncomeMiniMetricTile(
                                label = "Vacaciones",
                                value = formatMoney(row.monthlyVacacionesAccrual),
                                accentColor = scheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            HrIncomeMiniMetricTile(
                                label = "Indemniz.",
                                value = formatMoney(row.monthlyIndemnizacionAccrual),
                                accentColor = scheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Accumulated Year Benefits Footer
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ImperialTeal.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Prestaciones Acumuladas del Año",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatMoney(row.cumulativeBenefitsTotal),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = ImperialTeal
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HrIncomeHeadlineKpiTile(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.09f),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HrIncomeMiniMetricTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dialog to edit exact Aguinaldo & Vacaciones amounts (or reset to auto proportional) for a user & year.
 */
@Composable
fun HrEditBenefitsDialog(
    targetUser: UserEntity,
    year: Int,
    existingOverride: HrBenefitOverrideEntity?,
    calculatedAguinaldo: Double,
    calculatedVacaciones: Double,
    onDismiss: () -> Unit,
    onSave: (aguinaldoOverride: Double?, vacacionesOverride: Double?, daysTaken: Double, notes: String) -> Unit
) {
    var aguinaldoTxt by remember(targetUser.id, year) {
        mutableStateOf(existingOverride?.aguinaldoOverrideAmount?.toInt()?.toString() ?: "")
    }
    var vacacionesTxt by remember(targetUser.id, year) {
        mutableStateOf(existingOverride?.vacacionesOverrideAmount?.toInt()?.toString() ?: "")
    }
    var daysTakenTxt by remember(targetUser.id, year) {
        mutableStateOf((existingOverride?.vacacionesDaysTaken ?: 0.0).toString())
    }
    var notes by remember(targetUser.id, year) {
        mutableStateOf(existingOverride?.notes ?: "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hr_edit_benefits_dialog"),
        title = { Text("Editar Aguinaldo y Vacaciones ($year)", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Colaborador: ${targetUser.fullName}\nDeje el campo vacío para mantener el cálculo proporcional automático.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = aguinaldoTxt,
                    onValueChange = { aguinaldoTxt = it },
                    label = { Text("Monto Aguinaldo C$ (Auto: ${formatMoney(calculatedAguinaldo)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hr_edit_aguinaldo_input")
                )
                OutlinedTextField(
                    value = vacacionesTxt,
                    onValueChange = { vacacionesTxt = it },
                    label = { Text("Monto Vacaciones C$ (Auto: ${formatMoney(calculatedVacaciones)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hr_edit_vacaciones_input")
                )
                OutlinedTextField(
                    value = daysTakenTxt,
                    onValueChange = { daysTakenTxt = it },
                    label = { Text("Días de vacaciones ya gozados") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hr_edit_vac_days_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observación / Justificación") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ag = aguinaldoTxt.trim().toDoubleOrNull()
                    val vac = vacacionesTxt.trim().toDoubleOrNull()
                    val days = daysTakenTxt.trim().toDoubleOrNull() ?: 0.0
                    onSave(ag, vac, days, notes)
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("hr_edit_benefits_save_btn")
            ) {
                Text("Guardar Montos", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * HR -> Annual Holiday Calendar Section (applies configured holidays to Fixed-Salary users).
 */
fun LazyListScope.hrHolidaysManagementItems(
    uiState: MainUiState,
    actor: UserEntity,
    selectedYear: Int,
    onSelectYear: (Int) -> Unit,
    onSeedDefaultYear: (Int) -> Unit,
    onAddHoliday: () -> Unit,
    onEditHoliday: (HrHolidayEntity) -> Unit,
    onDeleteHoliday: (HrHolidayEntity) -> Unit,
    timeZone: TimeZone,
    serverNowMillis: Long
) {
    val canEdit = actor.roleEnum == UserRole.HR || actor.roleEnum.isExecutive
    val fixedUsersCount = uiState.scopedUsers.count { !it.isLiquidated && it.isActive && it.compEnum == CompensationType.FIXED }
    val todayKey = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone)
    val todayDisplay = HrManagementEngine.displayDateOf(serverNowMillis, timeZone)

    // Strict chronological ascending order (earliest date to latest date)
    val yearHolidays = uiState.scopedHrHolidays
        .filter { it.year == selectedYear }
        .sortedWith(
            compareBy<HrHolidayEntity> {
                HrManagementEngine.parseDateKeyToStartMillis(it.dateKey, timeZone) ?: Long.MAX_VALUE
            }.thenBy { it.dateKey }
        )

    val totalHolidaysCount = yearHolidays.size
    val appliedToDateCount = yearHolidays.count { it.appliesToFixedSalary && it.dateKey <= todayKey }
    val pendingUpcomingCount = yearHolidays.count { it.appliesToFixedSalary && it.dateKey > todayKey }

    item(key = "hr_holidays_header") {
        SectionHeader(
            title = "Calendario de Días Feriados ($selectedYear)",
            subtitle = "Ordenados de menor a mayor fecha • Aplican automáticamente a $fixedUsersCount usuario(s) de Salario Fijo",
            action = {
                if (canEdit) {
                    Button(
                        onClick = onAddHoliday,
                        colors = com.example.ui.components.createActionButtonColors(),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("hr_add_holiday_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Feriado")
                    }
                }
            }
        )
    }

    item(key = "hr_holidays_summary_kpis") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_holidays_summary_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMetricCard(
                title = "Total Feriados $selectedYear",
                value = "$totalHolidaysCount día(s)",
                subtitle = "Pendientes por fecha: $pendingUpcomingCount",
                icon = Icons.Default.Event,
                accentColor = InfoBlue,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Aplicados a la Fecha",
                value = "$appliedToDateCount día(s)",
                subtitle = "Corte actual: $todayDisplay",
                icon = Icons.Default.EventAvailable,
                accentColor = RiskGreen,
                modifier = Modifier.weight(1f)
            )
        }
    }

    item(key = "hr_holidays_year_bar") {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(selectedYear - 1, selectedYear, selectedYear + 1).distinct().forEach { yr ->
                        FilterChip(
                            selected = yr == selectedYear,
                            onClick = { onSelectYear(yr) },
                            label = { Text("Año $yr") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (canEdit) {
                    OutlinedButton(
                        onClick = { onSeedDefaultYear(selectedYear) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("hr_seed_holidays_btn")
                    ) {
                        Icon(Icons.Default.EventRepeat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Precargar Feriados Nacionales $selectedYear")
                    }
                }
            }
        }
    }

    if (yearHolidays.isEmpty()) {
        item(key = "hr_holidays_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No hay días feriados registrados para $selectedYear. Puede agregarlos manualmente o precargar el calendario anual.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(yearHolidays, key = { "hr_hol_${it.id}" }) { hol ->
            val isAppliedToDate = hol.appliesToFixedSalary && hol.dateKey <= todayKey
            val displayDate = HrManagementEngine.parseDateKeyToStartMillis(hol.dateKey, timeZone)
                ?.let { HrManagementEngine.displayDateOf(it, timeZone) }
                ?: hol.dateKey
            val badgeLabel = when {
                !hol.appliesToFixedSalary -> "INACTIVO"
                isAppliedToDate -> "APLICADO"
                else -> "PENDIENTE"
            }
            val badgeColor = when {
                !hol.appliesToFixedSalary -> MaterialTheme.colorScheme.onSurfaceVariant
                isAppliedToDate -> RiskGreen
                else -> RiskAmber
            }

            OutlinedCard(
                border = if (isAppliedToDate) BorderStroke(1.dp, RiskGreen.copy(alpha = 0.45f)) else CardDefaults.outlinedCardBorder(),
                colors = CardDefaults.outlinedCardColors(
                    containerColor = if (isAppliedToDate) RiskGreen.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth().testTag("hr_holiday_card_${hol.dateKey}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = badgeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (isAppliedToDate) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Text(
                                        text = badgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeColor
                                    )
                                }
                            }
                            Text(
                                text = displayDate,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = hol.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = buildString {
                                append("Factor pago: ${"%.1f".format(hol.payMultiplier)}x • ")
                                when {
                                    !hol.appliesToFixedSalary -> append("No aplica a Pago Fijo")
                                    isAppliedToDate -> append("Ya aplicado a $fixedUsersCount usuario(s) de Pago Fijo")
                                    else -> append("Se aplicará a $fixedUsersCount usuario(s) de Pago Fijo")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAppliedToDate) RiskGreen else if (hol.appliesToFixedSalary) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hol.notes.isNotBlank()) {
                            Text(hol.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (canEdit) {
                        Row {
                            IconButton(onClick = { onEditHoliday(hol) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar feriado")
                            }
                            IconButton(onClick = { onDeleteHoliday(hol) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar feriado", tint = RiskRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HrHolidayFormDialog(
    defaultYear: Int,
    editingHoliday: HrHolidayEntity?,
    onDismiss: () -> Unit,
    onSave: (dateKey: String, name: String, multiplier: Double, appliesToFixed: Boolean, notes: String) -> Unit
) {
    var dateKey by remember(editingHoliday?.id) { mutableStateOf(editingHoliday?.dateKey ?: "$defaultYear-01-01") }
    var name by remember(editingHoliday?.id) { mutableStateOf(editingHoliday?.name ?: "") }
    var multiplierTxt by remember(editingHoliday?.id) { mutableStateOf((editingHoliday?.payMultiplier ?: 2.0).toString()) }
    var appliesToFixed by remember(editingHoliday?.id) { mutableStateOf(editingHoliday?.appliesToFixedSalary ?: true) }
    var notes by remember(editingHoliday?.id) { mutableStateOf(editingHoliday?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hr_holiday_form_dialog"),
        title = {
            Text(
                text = if (editingHoliday == null) "Agregar Día Feriado" else "Editar Día Feriado",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SystemCalendarDateButton(
                    label = "Fecha del Feriado",
                    dateKey = dateKey,
                    onDateSelected = { dateKey = it },
                    timeZone = TimeZone.getDefault(),
                    dialogTitle = "Seleccionar Fecha de Feriado",
                    testTag = "hr_holiday_date_input",
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del Feriado") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hr_holiday_name_input")
                )
                OutlinedTextField(
                    value = multiplierTxt,
                    onValueChange = { multiplierTxt = it },
                    label = { Text("Multiplicador pago (ej. 2.0 = Doble)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Aplicar a usuarios de Pago Fijo", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Switch(checked = appliesToFixed, onCheckedChange = { appliesToFixed = it })
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        dateKey,
                        name,
                        multiplierTxt.toDoubleOrNull() ?: 2.0,
                        appliesToFixed,
                        notes
                    )
                },
                colors = if (editingHoliday == null) com.example.ui.components.createActionButtonColors() else ButtonDefaults.buttonColors(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("hr_holiday_save_btn")
            ) {
                if (editingHoliday == null) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(if (editingHoliday == null) "Agregar Feriado" else "Guardar Feriado", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
