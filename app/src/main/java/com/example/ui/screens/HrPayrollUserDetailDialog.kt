package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrPayrollDayStatus
import com.example.data.repository.HrPayrollUserPeriodDetail
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.TimeZone

/**
 * Detailed Payroll Period History Dialog shown when selecting a user from the generated payroll
 * in RRHH -> Nómina. Shows strictly data for the queried payroll date range [startDateKey]..[endDateKey]:
 * - Prominent highlighted Total a Pagar (Salario Neto) main hero panel with clean structured breakdown
 * - Total worked days & double/holiday days
 * - Loan deductions
 * - Non-worked draws & deductions (for Sellers & Rotators)
 * - Non-worked days & Management-recorded absences (for Administrators, Cashiers, Management & HR;
 *   assuming all days worked when no absence is registered by Management)
 * - Complete daily chronological history for the user in that period.
 */
@Composable
fun HrPayrollUserDetailDialog(
    user: UserEntity,
    startDateKey: String,
    endDateKey: String,
    uiState: MainUiState,
    timeZone: TimeZone,
    serverNowMillis: Long,
    onPrintDetail: (HrPayrollUserPeriodDetail) -> Unit,
    onDismiss: () -> Unit
) {
    val isSellerOrRotator = user.roleEnum.isStandardSeller
    var activeTab by remember(user.id, startDateKey, endDateKey) { mutableIntStateOf(0) }

    val detail: HrPayrollUserPeriodDetail = remember(
        user,
        startDateKey,
        endDateKey,
        uiState.users,
        uiState.booths,
        uiState.scopedDraws,
        uiState.scopedTickets,
        uiState.scopedSellerNonWorkedShifts,
        uiState.scopedSubstituteShifts,
        uiState.scopedRotatorBoothAssignments,
        uiState.scopedLoans,
        uiState.scopedHrHolidays,
        uiState.scopedHrBenefitOverrides,
        uiState.scopedAttendanceLogs,
        uiState.scopedHandovers,
        uiState.internalCollectionInvoices,
        uiState.externalCollectionInvoices,
        uiState.scopedHrStaffAbsences,
        serverNowMillis
    ) {
        HrManagementEngine.computePayrollUserPeriodDetail(
            user = user,
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            allUsers = uiState.users,
            allBooths = uiState.booths,
            allDraws = uiState.scopedDraws,
            allTickets = uiState.scopedTickets,
            nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
            substituteShifts = uiState.scopedSubstituteShifts,
            rotatorAssignments = uiState.scopedRotatorBoothAssignments,
            internalLoans = uiState.scopedLoans,
            holidays = uiState.scopedHrHolidays,
            benefitOverrides = uiState.scopedHrBenefitOverrides,
            attendanceLogs = uiState.scopedAttendanceLogs,
            handovers = uiState.scopedHandovers,
            collectionInvoices = uiState.internalCollectionInvoices + uiState.externalCollectionInvoices,
            staffAbsences = uiState.scopedHrStaffAbsences,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val periodDisplay = "${HrManagementEngine.formatDisplayDateKey(startDateKey, timeZone)} al ${HrManagementEngine.formatDisplayDateKey(endDateKey, timeZone)}"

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
                .fillMaxHeight(0.92f)
                .widthIn(max = 600.dp)
                .testTag("hr_payroll_user_detail_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Modal Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(MidnightNavy, InfoBlue)))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            text = "${user.roleEnum.labelEs} • ${user.compensationDisplayLabel} • ${detail.boothLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Consulta Nómina: $periodDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BurnishedGold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onPrintDetail(detail) },
                            modifier = Modifier.testTag("hr_payroll_user_detail_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Imprimir detalle de nómina", tint = Color.White)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("hr_payroll_user_detail_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar detalle de nómina", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. Main Hero Payment Panel — Re-architected to Spotlight TOTAL A PAGAR cleanly
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MidnightNavy,
                        border = BorderStroke(1.8.dp, BurnishedGold),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_payroll_user_net_salary_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(MidnightNavy, ImperialTeal)))
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Top Badge Row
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
                                        imageVector = Icons.Default.Payments,
                                        contentDescription = null,
                                        tint = BurnishedGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "TOTAL A PAGAR",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BurnishedGold
                                    )
                                }
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = "${detail.workedDaysCount}/${detail.totalDaysInRange} días trab.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            // Spotlight Centerpiece Total Payable Box
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.2.dp, BurnishedGold.copy(alpha = 0.75f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hr_payroll_user_total_payable_spotlight")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = formatMoney(detail.netPayable),
                                        style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Salario neto • $periodDisplay",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = BurnishedGoldLight,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Structured Breakdown Tiles (Base, Dobles, Préstamos, and Faltas if applicable)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HrHeroBreakdownChip(
                                    label = "Base",
                                    value = formatMoney(detail.grossBaseOrCommission),
                                    valueColor = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                HrHeroBreakdownChip(
                                    label = "Dobles",
                                    value = "+${formatMoney(detail.doubleDaysExtraPay)}",
                                    valueColor = if (detail.doubleDaysExtraPay > 0.0) BurnishedGoldLight else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.weight(1f)
                                )
                                HrHeroBreakdownChip(
                                    label = "Préstamos",
                                    value = "-${formatMoney(detail.loanDeduction)}",
                                    valueColor = if (detail.loanDeduction > 0.0) Color(0xFFFFB4AB) else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (!isSellerOrRotator && detail.staffAbsenceDeductionTotal > 0.0) {
                                Surface(
                                    color = RiskRed.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Descuento faltas aplicadas (${detail.adminNonWorkedDaysCount} día${if (detail.adminNonWorkedDaysCount == 1) "" else "s"})",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "-${formatMoney(detail.staffAbsenceDeductionTotal)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFFFDAD6)
                                        )
                                    }
                                }
                            }

                            if (detail.totalLiquidationReserve > 0.0) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Fondo Liquidación (Proporcional)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = BurnishedGoldLight
                                            )
                                            Text(
                                                text = formatMoney(detail.totalLiquidationReserve),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = BurnishedGold
                                            )
                                        }
                                        Text(
                                            text = "Ag ${formatMoney(detail.aguinaldoReserve)} • Vac ${formatMoney(detail.vacacionesReserve)} • Ind ${formatMoney(detail.indemnizacionReserve)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Core KPI Grid (Worked Days, Double Days, Loan Deductions, Non-Worked Draws / Non-Worked Days)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HrPayrollDetailMetricCard(
                            label = "Días Trabajados",
                            value = "${detail.workedDaysCount}",
                            subtext = if (!isSellerOrRotator && detail.adminNonWorkedDaysCount == 0) {
                                "de ${detail.totalDaysInRange} (asistencia completa)"
                            } else {
                                "de ${detail.totalDaysInRange} días"
                            },
                            accent = RiskGreen,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hr_payroll_user_worked_days")
                        )
                        HrPayrollDetailMetricCard(
                            label = "Días Dobles",
                            value = "${detail.doubleDaysCount}",
                            subtext = "+${formatMoney(detail.doubleDaysExtraPay)}",
                            accent = BurnishedGold,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hr_payroll_user_double_days")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HrPayrollDetailMetricCard(
                            label = "Deducción Préstamos",
                            value = "-${formatMoney(detail.loanDeduction)}",
                            subtext = "${detail.activeLoans.size} activo(s)",
                            accent = if (detail.loanDeduction > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hr_payroll_user_loan_deduction")
                        )
                        if (isSellerOrRotator) {
                            HrPayrollDetailMetricCard(
                                label = "Sorteos NO Vendidos",
                                value = "${detail.nonWorkedDrawsCount}",
                                subtext = "Desc: -${formatMoney(detail.nonWorkedDrawsDeductionTotal)}",
                                accent = if (detail.nonWorkedDrawsCount > 0) RiskRed else RiskGreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hr_payroll_user_nonworked_draws")
                            )
                        } else {
                            HrPayrollDetailMetricCard(
                                label = "Días NO Trabajados",
                                value = "${detail.adminNonWorkedDaysCount}",
                                subtext = if (detail.staffAbsenceDeductionTotal > 0.0) {
                                    "Desc: -${formatMoney(detail.staffAbsenceDeductionTotal)}"
                                } else {
                                    "Sin faltas (asume todos)"
                                },
                                accent = if (detail.adminNonWorkedDaysCount > 0) RiskRed else RiskGreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hr_payroll_user_admin_nonworked_days")
                            )
                        }
                    }

                    // Dedicated Seller Non-Worked Draws Deduction Highlight Strip
                    if (isSellerOrRotator && (detail.nonWorkedDrawsCount > 0 || detail.nonWorkedDrawsDeductionTotal > 0.0)) {
                        Surface(
                            color = RiskRed.copy(alpha = 0.09f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.40f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Deducciones por Sorteos NO Vendidos",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskRed
                                    )
                                    Text(
                                        text = "${detail.nonWorkedDrawsCount} sorteo(s) faltante(s) • ${detail.workedDrawsCount} vendido(s) en el período",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "-${formatMoney(detail.nonWorkedDrawsDeductionTotal)}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                            }
                        }
                    }

                    // Dedicated Non-Seller Staff Absence Deduction Strip (when Gerencia recorded absences)
                    if (!isSellerOrRotator && (detail.adminNonWorkedDaysCount > 0 || detail.staffAbsenceDeductionTotal > 0.0)) {
                        Surface(
                            color = RiskRed.copy(alpha = 0.09f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.40f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Faltas Registradas por Gerencia",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskRed
                                    )
                                    Text(
                                        text = "${detail.adminNonWorkedDaysCount} día(s) descontado(s) en este período",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "-${formatMoney(detail.staffAbsenceDeductionTotal)}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                            }
                        }
                    }

                    // 3. Double Days & Active Loans Breakdown (when present)
                    if (detail.doubleDaysRows.isNotEmpty()) {
                        OutlinedCard(
                            border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Detalle Días Dobles / Feriados (${detail.doubleDaysRows.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                                detail.doubleDaysRows.forEach { hol ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${HrManagementEngine.formatDisplayDateKey(hol.dateKey, timeZone)} • ${hol.name} (${hol.multiplier}x)",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "+${formatMoney(hol.extraPayAmount)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = RiskGreen
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (detail.activeLoans.isNotEmpty()) {
                        OutlinedCard(
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Detalle Deducción de Préstamos (${detail.activeLoans.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                detail.activeLoans.forEach { loan ->
                                    val cuota = loan.periodicDeductionAmount
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Saldo pendiente: ${formatMoney(loan.remainingBalance)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Cuota: -${formatMoney(cuota)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.Bold,
                                            color = RiskRed
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Tabs for Daily History vs Missed Draws (Sellers) / Non-Worked Days (Admin, Caja, Gerencia, RRHH)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            leadingIcon = {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    text = "Historial Diario (${detail.dailyHistory.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_payroll_detail_tab_history")
                        )
                        FilterChip(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            leadingIcon = {
                                Icon(Icons.Default.EventBusy, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    text = if (isSellerOrRotator) {
                                        "Sorteos NO Vend. (${detail.nonWorkedDrawsCount})"
                                    } else {
                                        "Días NO Trabaj. (${detail.adminNonWorkedDaysCount})"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_payroll_detail_tab_absences")
                        )
                    }

                    // 5. Tab Content
                    if (activeTab == 0) {
                        if (detail.dailyHistory.isEmpty()) {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "No hay días registrados dentro del intervalo consultado ($periodDisplay).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            detail.dailyHistory.forEach { day ->
                                val badgeColor = when (day.status) {
                                    HrPayrollDayStatus.WORKED -> RiskGreen
                                    HrPayrollDayStatus.DOUBLE_DAY -> BurnishedGold
                                    HrPayrollDayStatus.PARTIAL_MISSED -> RiskAmber
                                    HrPayrollDayStatus.NON_WORKED -> RiskRed
                                }
                                OutlinedCard(
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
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
                                                Text(
                                                    text = HrManagementEngine.formatDisplayDateKey(day.dateKey, timeZone),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Surface(
                                                    color = badgeColor.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = day.status.labelEs,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (day.status == HrPayrollDayStatus.DOUBLE_DAY) DeepInkText else badgeColor,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = when {
                                                    day.status == HrPayrollDayStatus.NON_WORKED && day.deductedAmount > 0.0 -> "-${formatMoney(day.deductedAmount)}"
                                                    day.earnedAmount > 0.0 -> "+${formatMoney(day.earnedAmount)}"
                                                    else -> formatMoney(0.0)
                                                },
                                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = when {
                                                    day.status == HrPayrollDayStatus.NON_WORKED && day.deductedAmount > 0.0 -> RiskRed
                                                    day.earnedAmount > 0.0 -> RiskGreen
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        if (isSellerOrRotator) {
                                            Text(
                                                text = "Vendidos: ${day.workedDrawsCount} • NO vendidos: ${day.nonWorkedDrawsCount} • Venta: ${formatMoney(day.salesAmount)}" +
                                                    if (day.deductedAmount > 0.0) " • Desc: -${formatMoney(day.deductedAmount)}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (day.deductedAmount > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (day.attendanceNote.isNotBlank()) {
                                            Text(
                                                text = day.attendanceNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (day.status == HrPayrollDayStatus.NON_WORKED) RiskRed else ImperialTeal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isSellerOrRotator) {
                        // Seller / Rotator Non-Worked Draws & Deductions list
                        if (detail.nonWorkedDraws.isEmpty()) {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Sin sorteos NO vendidos en el período consultado ($periodDisplay).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RiskGreen,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            detail.nonWorkedDraws.forEach { row ->
                                val badgeColor = if (row.nobodySold) RiskAmber else RiskRed
                                Surface(
                                    color = badgeColor.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${HrManagementEngine.formatDisplayDateKey(row.dateKey, timeZone)} • ${row.shiftSlot.labelEs} (${row.drawName})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "-${formatMoney(row.earnedOrDeductedAmount)}",
                                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = RiskRed
                                            )
                                        }
                                        Text(
                                            text = "Puesto: ${row.boothName} • ${if (row.nobodySold) "Nadie vendió" else "Cubierto por: ${row.soldByName} (${formatMoney(row.salesAmount)})"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Non-seller Fixed-Salary staff (Administrators, Cashiers, Management, HR) Non-Worked Days
                        if (detail.staffAbsencesInPeriod.isEmpty()) {
                            OutlinedCard(
                                border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.40f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = RiskGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Sin faltas registradas por Gerencia en el período ($periodDisplay). Se asume que trabajó todos los días.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RiskGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            detail.staffAbsencesInPeriod.forEach { absence ->
                                Surface(
                                    color = RiskRed.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.EventBusy,
                                                    contentDescription = null,
                                                    tint = RiskRed,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = HrManagementEngine.formatDisplayDateKey(absence.absenceDateKey, timeZone),
                                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                            if (absence.dailySalaryDeduction > 0.0) {
                                                Text(
                                                    text = "-${formatMoney(absence.dailySalaryDeduction)}",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = RiskRed
                                                )
                                            } else {
                                                Surface(
                                                    color = RiskRed.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "NO TRABAJADO",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = RiskRed,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (absence.reason.isNotBlank()) {
                                            Text(
                                                text = "Motivo: ${absence.reason}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "Registrado por: ${absence.recordedByName} (${absence.recordedByRole})",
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
        }
    }
}

@Composable
private fun HrHeroBreakdownChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HrPayrollDetailMetricCard(
    label: String,
    value: String,
    subtext: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
