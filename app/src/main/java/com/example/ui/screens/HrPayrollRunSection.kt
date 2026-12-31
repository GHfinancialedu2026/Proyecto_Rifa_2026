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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrPayrollRunComputation
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.TimeZone

/**
 * Compact HR -> Nómina generator & saved payroll history with two categories:
 * - Operativos (Vendedor, Administrador, Rotador)
 * - Administración (RRHH, Gerencia, Caja)
 * Features:
 * - Compact high-density panels for fast scanning
 * - Automatic Caja deduction & Liquidation Fund accrual
 * - Strict anti-duplicate / anti-overlap date range enforcement
 * - Edit & Delete strictly restricted to Management (Gerencia) and Owner (Dueño)
 */
@OptIn(ExperimentalMaterial3Api::class)
fun LazyListScope.hrBatchPayrollRunItems(
    uiState: MainUiState,
    actor: UserEntity,
    payrollSubView: Int,
    onSelectPayrollSubView: (Int) -> Unit,
    category: HrPayrollCategory,
    onSelectCategory: (HrPayrollCategory) -> Unit,
    historyCategoryFilter: HrPayrollCategory?,
    onSelectHistoryCategoryFilter: (HrPayrollCategory?) -> Unit,
    frequency: HrPayrollFrequency,
    onSelectFrequency: (HrPayrollFrequency) -> Unit,
    startDateKey: String,
    onStartDateChange: (String) -> Unit,
    endDateKey: String,
    onEndDateChange: (String) -> Unit,
    timeZone: TimeZone,
    onSavePayrollRun: (HrPayrollRunComputation) -> Unit,
    onPrintPayrollRun: (HrPayrollRunComputation) -> Unit,
    onReprintSavedRun: (HrPayrollRunEntity) -> Unit,
    onEditSavedRun: (HrPayrollRunEntity) -> Unit,
    onDeleteSavedRun: (HrPayrollRunEntity) -> Unit,
    onSelectPayrollUser: (UserEntity) -> Unit
) {
    val canSave = actor.roleEnum == UserRole.HR || actor.roleEnum.isExecutive
    val canModifyOrDelete = actor.roleEnum.isExecutive

    val parsedStart = HrManagementEngine.parseDateKeyToStartMillis(startDateKey.trim(), timeZone)
    val parsedEnd = HrManagementEngine.parseDateKeyToEndMillis(endDateKey.trim(), timeZone)
    val datesValid = parsedStart != null && parsedEnd != null && parsedStart <= parsedEnd

    val savedRuns = uiState.scopedHrPayrollRuns
    val overlappingRuns = if (datesValid) {
        HrManagementEngine.findOverlappingPayrollRuns(
            category = category,
            startDateKey = startDateKey.trim(),
            endDateKey = endDateKey.trim(),
            existingRuns = savedRuns,
            timeZone = timeZone
        )
    } else {
        emptyList()
    }
    val hasOverlapConflict = overlappingRuns.isNotEmpty()

    val computation = HrManagementEngine.computePayrollRun(
        category = category,
        frequency = frequency,
        startDateKey = startDateKey.trim(),
        endDateKey = endDateKey.trim(),
        users = uiState.scopedUsers,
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

    val operationalCount = uiState.scopedUsers.count {
        it.isActive && !it.isLiquidated && it.compEnum == CompensationType.FIXED && it.roleEnum in HrPayrollCategory.OPERATIONAL.includedRoles
    }
    val adminStaffCount = uiState.scopedUsers.count {
        it.isActive && !it.isLiquidated && it.compEnum == CompensationType.FIXED && it.roleEnum in HrPayrollCategory.ADMINISTRATION.includedRoles
    }
    val liveCajaBalance = uiState.systemPrefs.capitalBancaBalance
    val liveLiquidationFund = uiState.systemPrefs.benefitsReserveBalance
    val projectedCajaAfter = (liveCajaBalance - computation.totalCajaDeducted).coerceAtLeast(0.0)
    val cajaInsufficient = computation.totalCajaDeducted > liveCajaBalance

    // Compact Sub-View Switcher: Planilla vs Fondo de Liquidaciones
    item(key = "hr_payroll_subview_bar") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = { onSelectPayrollSubView(0) },
                shape = RoundedCornerShape(10.dp),
                color = if (payrollSubView == 0) MidnightNavy else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(
                    width = if (payrollSubView == 0) 1.5.dp else 1.dp,
                    color = if (payrollSubView == 0) BurnishedGold else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("hr_payroll_view_generator_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = if (payrollSubView == 0) BurnishedGoldLight else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Planilla",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (payrollSubView == 0) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
            Surface(
                onClick = { onSelectPayrollSubView(1) },
                shape = RoundedCornerShape(10.dp),
                color = if (payrollSubView == 1) MidnightNavy else BurnishedGold.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, BurnishedGold),
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag("hr_payroll_view_liq_fund_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Savings,
                        contentDescription = null,
                        tint = if (payrollSubView == 1) BurnishedGoldLight else BurnishedGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "Fondo Liquidaciones",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (payrollSubView == 1) Color.White else DeepInkText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatMoney(liveLiquidationFund),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (payrollSubView == 1) BurnishedGoldLight else BurnishedGold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (payrollSubView != 0) return

    // Compact Category + Period Controls Card
    item(key = "hr_batch_payroll_controls") {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_payroll_controls_card")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Category Selector: Operativos vs Administración
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isOp = category == HrPayrollCategory.OPERATIONAL
                    Surface(
                        onClick = { onSelectCategory(HrPayrollCategory.OPERATIONAL) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isOp) InfoBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (isOp) InfoBlue else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_payroll_cat_operational")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Operativos ($operationalCount)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isOp) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "Vend. • Admin • Rot. • Pago Fijo",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOp) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val isAdm = category == HrPayrollCategory.ADMINISTRATION
                    Surface(
                        onClick = { onSelectCategory(HrPayrollCategory.ADMINISTRATION) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isAdm) ImperialTeal else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (isAdm) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_payroll_cat_administration")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Administración ($adminStaffCount)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isAdm) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "RRHH • Gerencia • Caja • Fijo",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAdm) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Frequency Segmented Row
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    HrPayrollFrequency.entries.forEachIndexed { index, freq ->
                        val freqIcon = when (freq) {
                            HrPayrollFrequency.WEEKLY -> Icons.Default.DateRange
                            HrPayrollFrequency.BIWEEKLY -> Icons.Default.CalendarViewWeek
                            HrPayrollFrequency.MONTHLY -> Icons.Default.CalendarMonth
                        }
                        SegmentedButton(
                            selected = frequency == freq,
                            onClick = { onSelectFrequency(freq) },
                            shape = SegmentedButtonDefaults.itemShape(index, HrPayrollFrequency.entries.size),
                            icon = {},
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("hr_payroll_freq_${freq.name.lowercase()}")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(freqIcon, contentDescription = null, modifier = Modifier.size(15.dp))
                                Text(freq.labelEs, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }

                // Calendar-backed Date Range Selectors
                HrPayrollDateRangeCalendarRow(
                    startDateKey = startDateKey,
                    endDateKey = endDateKey,
                    hasStartError = parsedStart == null || (parsedEnd != null && parsedStart > parsedEnd),
                    hasEndError = parsedEnd == null || (parsedStart != null && parsedStart > parsedEnd),
                    timeZone = timeZone,
                    onStartDateSelected = onStartDateChange,
                    onEndDateSelected = onEndDateChange
                )

                // Duplicate / Overlapping Date Range Hard Blocker Banner
                if (hasOverlapConflict) {
                    val conflict = overlappingRuns.first()
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.5.dp, RiskRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_payroll_overlap_denied_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Fechas bloqueadas: Ya existe nómina de ${category.labelEs} (${conflict.folioNumber}) del ${conflict.startDateKey} al ${conflict.endDateKey}. No se puede regenerar fechas ya pagadas.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                        }
                    }
                }
            }
        }
    }

    // Compact Financial Summary + Caja Deduction + Actions Card
    item(key = "hr_batch_payroll_summary") {
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_payroll_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Resumen ${category.labelEs} • Pago Fijo (${computation.lines.size} usu.)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Bruto: ${formatMoney(computation.totalGrossEarned)}${if (computation.totalHolidayPay > 0.0) " • Fer: +${formatMoney(computation.totalHolidayPay)}" else ""}${if (computation.totalDeductions > 0.0) " • Prést: -${formatMoney(computation.totalDeductions)}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Row 1: Prominent A Pagar + Fondo Liquidación (Proporcional) side-by-side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HrPayrollHighlightAmountPanel(
                        title = "A Pagar (Planilla)",
                        subtitle = "Neto a colaboradores",
                        amount = formatMoney(computation.totalNetPayable),
                        accent = RiskGreen,
                        icon = Icons.Default.Payments,
                        testTag = "hr_payroll_summary_net_payable",
                        modifier = Modifier.weight(1f)
                    )
                    HrPayrollHighlightAmountPanel(
                        title = "Fondo Liquidación",
                        subtitle = "Apartado proporcional",
                        amount = formatMoney(computation.totalLiquidationCajaReserve),
                        accent = BurnishedGold,
                        icon = Icons.Default.Savings,
                        testTag = "hr_payroll_summary_liq_reserve",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 2: Standalone Full-Width Deducir de Caja Panel directly below A Pagar & Fondo Liquidación
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MidnightNavy,
                    border = BorderStroke(1.5.dp, if (cajaInsufficient) RiskAmber else BurnishedGold),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_payroll_summary_deduct_caja")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(MidnightNavy, InfoBlue)))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = BurnishedGold,
                                        modifier = Modifier
                                            .padding(7.dp)
                                            .size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "TOTAL A DEDUCIR DE CAJA",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BurnishedGold
                                    )
                                    Text(
                                        text = "Planilla Neta + Fondo Liquidación Proporcional",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.82f)
                                    )
                                }
                            }
                            Text(
                                text = formatMoney(computation.totalCajaDeducted),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Surface(
                            color = if (cajaInsufficient) RiskAmberContainer else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Saldo Caja actual: ${formatMoney(liveCajaBalance)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = if (cajaInsufficient) DeepInkText else Color.White.copy(alpha = 0.90f)
                                )
                                Text(
                                    text = "Queda: ${formatMoney(projectedCajaAfter)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (cajaInsufficient) RiskRed else BurnishedGold
                                )
                            }
                        }
                    }
                }

                // Row 3: Prominent Highlighted Reserve Breakdown ("Dinero a Apartar para Liquidaciones")
                Surface(
                    color = BurnishedGold.copy(alpha = 0.13f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, BurnishedGold.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_payroll_reserve_breakdown_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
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
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = BurnishedGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Dinero a Apartar — Desglose Proporcional",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HrPayrollReserveMetricTile(
                                label = "Aguinaldo",
                                value = formatMoney(computation.totalAguinaldoReserve),
                                accent = RiskGreen,
                                modifier = Modifier.weight(1f)
                            )
                            HrPayrollReserveMetricTile(
                                label = "Vacaciones",
                                value = formatMoney(computation.totalVacacionesReserve),
                                accent = InfoBlue,
                                modifier = Modifier.weight(1f)
                            )
                            HrPayrollReserveMetricTile(
                                label = "Indemnización",
                                value = formatMoney(computation.totalIndemnizacionReserve),
                                accent = ImperialTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Actions Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (canSave) {
                        Button(
                            onClick = { onSavePayrollRun(computation) },
                            enabled = datesValid && !hasOverlapConflict && computation.lines.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.45f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_save_payroll_run_btn")
                        ) {
                            Icon(
                                imageVector = if (hasOverlapConflict) Icons.Default.Block else Icons.Default.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (hasOverlapConflict) "Fechas Ya Pagadas" else "Guardar y Deducir Caja",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onPrintPayrollRun(computation) },
                        enabled = datesValid && computation.lines.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(0.85f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_print_payroll_run_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }

    // Compact Per-Employee Lines
    item(key = "hr_batch_payroll_lines_title") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Detalle ${category.labelEs} (${computation.lines.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Toca un usuario para ver detalle",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (computation.lines.isEmpty()) {
        item(key = "hr_batch_payroll_empty_lines") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No hay colaboradores activos de tipo Pago Fijo en la categoría ${category.labelEs} (${category.rolesSummaryEs}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    } else {
        items(computation.lines, key = { "prline_${category.name}_${it.user.id}" }) { line ->
            val baseLabel = when {
                line.user.roleEnum.isStandardSeller && line.user.compEnum == CompensationType.FIXED -> "Turnos"
                line.user.compEnum == CompensationType.FIXED -> "Sal. Neto"
                else -> "Comisión"
            }
            OutlinedCard(
                onClick = { onSelectPayrollUser(line.user) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("hr_payroll_user_row_${line.user.id}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = line.user.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            RoleChip(role = line.user.roleEnum)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = formatMoney(line.netPayable),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Ver detalle de ${line.user.fullName}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$baseLabel: ${formatMoney(line.grossSalaryOrCommission)}" +
                                (if (!line.user.roleEnum.isStandardSeller && line.nonWorkedDrawsCount > 0) " • Faltas: ${line.nonWorkedDrawsCount}d" else "") +
                                (if (line.holidayBonus > 0.0) " • Fer: +${formatMoney(line.holidayBonus)}" else "") +
                                (if (line.loanDeduction > 0.0) " • Prést: -${formatMoney(line.loanDeduction)}" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!line.user.roleEnum.isStandardSeller && line.nonWorkedDrawsCount > 0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Liq: ${formatMoney(line.totalLiquidationReserve)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = BurnishedGold
                        )
                    }
                    if (line.totalLiquidationReserve > 0.0) {
                        Text(
                            text = "Ag ${formatMoney(line.aguinaldoReserve)} • Vac ${formatMoney(line.vacacionesReserve)} • Ind ${formatMoney(line.indemnizacionReserve)} • ${line.boothLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // Compact Saved Payrolls History (with Gerencia / Dueño only Edit & Delete)
    val filteredSavedRuns = savedRuns.filter { historyCategoryFilter == null || it.categoryEnum == historyCategoryFilter }
    item(key = "hr_saved_payroll_runs_header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nóminas Guardadas (${filteredSavedRuns.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!canModifyOrDelete) {
                    Text(
                        text = "Editar/Eliminar: solo Gerencia/Dueño",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (savedRuns.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = historyCategoryFilter == null,
                        onClick = { onSelectHistoryCategoryFilter(null) },
                        label = { Text("Todas (${savedRuns.size})", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    HrPayrollCategory.entries.forEach { cat ->
                        val c = savedRuns.count { it.categoryEnum == cat }
                        FilterChip(
                            selected = historyCategoryFilter == cat,
                            onClick = { onSelectHistoryCategoryFilter(if (historyCategoryFilter == cat) null else cat) },
                            label = { Text("${cat.labelEs} ($c)", maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }

    if (filteredSavedRuns.isEmpty()) {
        item(key = "hr_saved_payroll_runs_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Aún no hay nóminas guardadas para esta categoría.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    } else {
        items(filteredSavedRuns, key = { "saved_run_${it.id}" }) { run ->
            HrCompactSavedPayrollCard(
                run = run,
                canModifyOrDelete = canModifyOrDelete,
                onReprint = { onReprintSavedRun(run) },
                onEdit = { onEditSavedRun(run) },
                onDelete = { onDeleteSavedRun(run) }
            )
        }
    }
}

@Composable
private fun HrCompactSavedPayrollCard(
    run: HrPayrollRunEntity,
    canModifyOrDelete: Boolean,
    onReprint: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember(run.id) { mutableStateOf(false) }
    val catColor = if (run.categoryEnum == HrPayrollCategory.OPERATIONAL) InfoBlue else ImperialTeal

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_saved_payroll_card_${run.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = run.folioNumber,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        Surface(
                            color = catColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, catColor.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = run.categoryEnum.labelEs,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = "${run.startDateKey} al ${run.endDateKey} • ${run.frequencyEnum.labelEs} • ${run.employeeCount} usu.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (expanded) "Ocultar" else "Detalle", style = MaterialTheme.typography.labelSmall)
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HrCompactCountPill(
                    label = "Pagado",
                    value = formatMoney(run.totalNetPayable),
                    accent = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
                HrCompactCountPill(
                    label = "Fondo Liq.",
                    value = formatMoney(run.totalLiquidationCajaReserve),
                    accent = BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
                HrCompactCountPill(
                    label = "Caja (-)",
                    value = formatMoney(run.effectiveTotalCajaDeducted),
                    accent = InfoBlue,
                    modifier = Modifier.weight(1f)
                )
            }

            if (expanded) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Reserva: Aguin ${formatMoney(run.totalAguinaldoReserve)} • Vac ${formatMoney(run.totalVacacionesReserve)} • Indem ${formatMoney(run.totalIndemnizacionReserve)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BurnishedGold
                        )
                        Text(
                            text = "Por: ${run.createdByName}" +
                                (if (run.updatedByName.isNotBlank()) " • Modificado por: ${run.updatedByName}" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (run.notes.isNotBlank()) {
                            Text(
                                text = "Nota: ${run.notes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (run.breakdownSummary.isNotBlank()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                            Text(
                                text = run.breakdownSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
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
                OutlinedButton(
                    onClick = onReprint,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Imprimir", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                if (canModifyOrDelete) {
                    OutlinedButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_payroll_edit_btn_${run.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Editar", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_payroll_delete_btn_${run.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Eliminar", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HrPayrollDateRangeCalendarRow(
    startDateKey: String,
    endDateKey: String,
    hasStartError: Boolean,
    hasEndError: Boolean,
    timeZone: TimeZone,
    onStartDateSelected: (String) -> Unit,
    onEndDateSelected: (String) -> Unit
) {
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    val utcTz = remember { TimeZone.getTimeZone("UTC") }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HrPayrollCalendarDateButton(
            label = "Desde",
            displayDate = HrManagementEngine.formatDisplayDateKey(startDateKey, timeZone),
            isError = hasStartError,
            onClick = { showStartPicker = true },
            testTag = "hr_payroll_start_input",
            modifier = Modifier.weight(1f)
        )
        HrPayrollCalendarDateButton(
            label = "Hasta",
            displayDate = HrManagementEngine.formatDisplayDateKey(endDateKey, timeZone),
            isError = hasEndError,
            onClick = { showEndPicker = true },
            testTag = "hr_payroll_end_input",
            modifier = Modifier.weight(1f)
        )
    }

    if (showStartPicker) {
        val initialUtcMillis = remember(startDateKey) {
            HrManagementEngine.parseDateKeyToStartMillis(startDateKey, utcTz)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            val pickedKey = HrManagementEngine.dayKeyOf(utcMs, utcTz)
                            onStartDateSelected(pickedKey)
                            if (endDateKey.isNotBlank() && pickedKey > endDateKey) {
                                onEndDateSelected(pickedKey)
                            }
                        }
                        showStartPicker = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Aceptar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showStartPicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancelar") }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = "Seleccionar Fecha Desde",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    )
                }
            )
        }
    }

    if (showEndPicker) {
        val initialUtcMillis = remember(endDateKey) {
            HrManagementEngine.parseDateKeyToStartMillis(endDateKey, utcTz)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            val pickedKey = HrManagementEngine.dayKeyOf(utcMs, utcTz)
                            onEndDateSelected(pickedKey)
                            if (startDateKey.isNotBlank() && pickedKey < startDateKey) {
                                onStartDateSelected(pickedKey)
                            }
                        }
                        showEndPicker = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Aceptar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEndPicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancelar") }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = "Seleccionar Fecha Hasta",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun HrPayrollCalendarDateButton(
    label: String,
    displayDate: String,
    isError: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isError) RiskRed else MaterialTheme.colorScheme.outline
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isError) RiskRed.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isError) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 52.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isError) RiskRed else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = displayDate,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = "Abrir calendario $label",
                tint = if (isError) RiskRed else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun HrPayrollHighlightAmountPanel(
    title: String,
    subtitle: String,
    amount: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = DeepInkText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HrPayrollReserveMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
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
        }
    }
}

