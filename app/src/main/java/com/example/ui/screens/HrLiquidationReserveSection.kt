package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.TimeZone

private sealed class LiquidationFundLedgerEntry(
    val keyId: String,
    val timestamp: Long
) {
    data class PayrollAccrual(val run: HrPayrollRunEntity) :
        LiquidationFundLedgerEntry("accrual_${run.id}", run.createdAt)

    data class LiquidationDisbursement(val liquidation: HrContractLiquidationEntity) :
        LiquidationFundLedgerEntry("disb_${liquidation.id}", liquidation.createdAt)

    data class BenefitSettlementDisbursement(val settlement: HrBenefitSettlementEntity) :
        LiquidationFundLedgerEntry("settle_${settlement.id}", settlement.createdAt)
}

/**
 * Dedicated section inside HR -> Nómina showing exact cash set aside in Caja for Liquidations
 * ("Fondo de Liquidaciones") with component totals and complete chronological deposit & payout history.
 */
fun LazyListScope.hrLiquidationReserveItems(
    uiState: MainUiState,
    filterMode: Int, // 0=Todos, 1=Operativos, 2=Administración, 3=Egresos Liquidación
    onSelectFilterMode: (Int) -> Unit,
    timeZone: TimeZone,
    onPrintFundReport: () -> Unit
) {
    val liveReserveBalance = uiState.systemPrefs.benefitsReserveBalance
    val savedRuns = uiState.scopedHrPayrollRuns
    val liquidations = uiState.scopedHrContractLiquidations
    val benefitSettlements = uiState.scopedHrBenefitSettlements

    val totalAccruedAll = savedRuns.sumOf { it.totalLiquidationCajaReserve }
    val totalAccruedOperational = savedRuns
        .filter { it.categoryEnum == HrPayrollCategory.OPERATIONAL }
        .sumOf { it.totalLiquidationCajaReserve }
    val totalAccruedAdmin = savedRuns
        .filter { it.categoryEnum == HrPayrollCategory.ADMINISTRATION }
        .sumOf { it.totalLiquidationCajaReserve }
    val totalAguinaldoAccrued = savedRuns.sumOf { it.totalAguinaldoReserve }
    val totalVacacionesAccrued = savedRuns.sumOf { it.totalVacacionesReserve }
    val totalIndemnizacionAccrued = savedRuns.sumOf { it.totalIndemnizacionReserve }
    val totalDisbursedBenefits = liquidations.sumOf {
        it.aguinaldoAmount + it.vacacionesAmount + it.indemnizacionAmount
    } + benefitSettlements.sumOf { it.totalAmount }

    val ledgerEntries = buildList<LiquidationFundLedgerEntry> {
        if (filterMode == 0 || filterMode == 1) {
            savedRuns
                .filter { it.categoryEnum == HrPayrollCategory.OPERATIONAL && it.totalLiquidationCajaReserve > 0.0 }
                .forEach { add(LiquidationFundLedgerEntry.PayrollAccrual(it)) }
        }
        if (filterMode == 0 || filterMode == 2) {
            savedRuns
                .filter { it.categoryEnum == HrPayrollCategory.ADMINISTRATION && it.totalLiquidationCajaReserve > 0.0 }
                .forEach { add(LiquidationFundLedgerEntry.PayrollAccrual(it)) }
        }
        if (filterMode == 0 || filterMode == 3) {
            liquidations.forEach { add(LiquidationFundLedgerEntry.LiquidationDisbursement(it)) }
            benefitSettlements.forEach { add(LiquidationFundLedgerEntry.BenefitSettlementDisbursement(it)) }
        }
    }.sortedByDescending { it.timestamp }

    // Hero Exact Balance Card
    item(key = "hr_liq_fund_hero") {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MidnightNavy,
            border = BorderStroke(1.5.dp, BurnishedGold),
            shadowElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_liquidation_fund_hero")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(MidnightNavy, InfoBlue)))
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
                            text = "TOTAL EN CAJA PARA LIQUIDACIONES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = BurnishedGoldLight
                        )
                        Text(
                            text = formatMoney(liveReserveBalance),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    OutlinedButton(
                        onClick = onPrintFundReport,
                        border = BorderStroke(1.dp, BurnishedGoldLight),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BurnishedGoldLight),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hr_liq_fund_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir", style = MaterialTheme.typography.labelSmall)
                    }
                }

                // Compact Summary Strip: Accrued vs Paid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text("Apartado Nóminas", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                            Text(
                                text = "+${formatMoney(totalAccruedAll)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreenContainer,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text("Pagado Liquidaciones", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                            Text(
                                text = "-${formatMoney(totalDisbursedBenefits)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRedContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    // Compact Component Breakdown Card (Aguinaldo / Vacaciones / Indemnización + Category Split)
    item(key = "hr_liq_fund_breakdown") {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Desglose Acumulado por Concepto (${savedRuns.size} nómina(s))",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HrCompactCountPill(
                        label = "Aguinaldo",
                        value = formatMoney(totalAguinaldoAccrued),
                        accent = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    HrCompactCountPill(
                        label = "Vacaciones",
                        value = formatMoney(totalVacacionesAccrued),
                        accent = ImperialTeal,
                        modifier = Modifier.weight(1f)
                    )
                    HrCompactCountPill(
                        label = "Indemniz.",
                        value = formatMoney(totalIndemnizacionAccrued),
                        accent = BurnishedGold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Por categoría: Operativos ${formatMoney(totalAccruedOperational)} • Administración ${formatMoney(totalAccruedAdmin)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Filter Strip
    item(key = "hr_liq_fund_filters") {
        val filters = listOf(
            0 to "Todos",
            1 to "Operativos",
            2 to "Administración",
            3 to "Egresos Liq."
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filters.forEach { (id, label) ->
                FilterChip(
                    selected = filterMode == id,
                    onClick = { onSelectFilterMode(id) },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("hr_liq_fund_filter_$id")
                )
            }
        }
    }

    item(key = "hr_liq_fund_history_hdr") {
        Text(
            text = "Historial de Movimientos del Fondo (${ledgerEntries.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold
        )
    }

    if (ledgerEntries.isEmpty()) {
        item(key = "hr_liq_fund_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sin movimientos registrados en el Fondo de Liquidaciones con este filtro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    } else {
        items(ledgerEntries, key = { it.keyId }) { entry ->
            when (entry) {
                is LiquidationFundLedgerEntry.PayrollAccrual -> {
                    HrLiquidationFundAccrualCard(run = entry.run, timeZone = timeZone)
                }
                is LiquidationFundLedgerEntry.LiquidationDisbursement -> {
                    HrLiquidationFundDisbursementCard(liquidation = entry.liquidation, timeZone = timeZone)
                }
                is LiquidationFundLedgerEntry.BenefitSettlementDisbursement -> {
                    HrBenefitSettlementFundCard(settlement = entry.settlement, timeZone = timeZone)
                }
            }
        }
    }
}

@Composable
private fun HrLiquidationFundAccrualCard(
    run: HrPayrollRunEntity,
    timeZone: TimeZone
) {
    var expanded by remember(run.id) { mutableStateOf(false) }
    val catColor = if (run.categoryEnum == HrPayrollCategory.OPERATIONAL) InfoBlue else ImperialTeal

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        color = RiskGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "+ APORTE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Surface(
                        color = catColor.copy(alpha = 0.14f),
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
                    Text(
                        text = run.folioNumber,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "+${formatMoney(run.totalLiquidationCajaReserve)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = RiskGreen
                )
            }
            Text(
                text = "Periodo: ${run.startDateKey} al ${run.endDateKey} • ${run.employeeCount} usu. • ${HrManagementEngine.displayDateOf(run.createdAt, timeZone)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ag ${formatMoney(run.totalAguinaldoReserve)} • Vac ${formatMoney(run.totalVacacionesReserve)} • Ind ${formatMoney(run.totalIndemnizacionReserve)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (expanded) "Ocultar" else "Detalle", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (expanded && run.breakdownSummary.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = run.breakdownSummary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HrLiquidationFundDisbursementCard(
    liquidation: HrContractLiquidationEntity,
    timeZone: TimeZone
) {
    val benefitsPaid = liquidation.aguinaldoAmount + liquidation.vacacionesAmount + liquidation.indemnizacionAmount
    OutlinedCard(
        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.45f)),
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        color = RiskRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "- LIQUIDACIÓN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = liquidation.userFullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "-${formatMoney(benefitsPaid)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = RiskRed
                )
            }
            Text(
                text = "${liquidation.folioNumber} • ${liquidation.roleEnum.labelEs} • ${liquidation.motiveEnum.labelEs} • Baja: ${HrManagementEngine.displayDateOf(liquidation.terminationDateMillis, timeZone)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Descontado del fondo: Ag ${formatMoney(liquidation.aguinaldoAmount)} • Vac ${formatMoney(liquidation.vacacionesAmount)} • Ind ${formatMoney(liquidation.indemnizacionAmount)}",
                style = MaterialTheme.typography.labelSmall,
                color = RiskRed
            )
        }
    }
}

@Composable
private fun HrBenefitSettlementFundCard(
    settlement: HrBenefitSettlementEntity,
    timeZone: TimeZone
) {
    OutlinedCard(
        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.45f)),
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        color = RiskRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "- AGUIN./VAC.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = settlement.userFullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "-${formatMoney(settlement.totalAmount)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = RiskRed
                )
            }
            Text(
                text = "${settlement.folioNumber} • ${settlement.benefitTypeEnum.labelEs} • ${HrManagementEngine.formatDisplayDateKey(settlement.periodStartDateKey, timeZone)} al ${HrManagementEngine.formatDisplayDateKey(settlement.periodEndDateKey, timeZone)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Descontado del fondo: Ag ${formatMoney(settlement.aguinaldoAmount)} • Vac ${formatMoney(settlement.vacacionesAmount)} • Por ${settlement.processedByName}",
                style = MaterialTheme.typography.labelSmall,
                color = RiskRed
            )
        }
    }
}

/**
 * Executive-only (Gerencia / Dueño) dialog to modify a generated payroll run
 * with live overlap validation and automatic Caja / Fondo de Liquidaciones delta preview.
 */
@Composable
fun HrEditPayrollRunDialog(
    run: HrPayrollRunEntity,
    allSavedRuns: List<HrPayrollRunEntity>,
    timeZone: TimeZone,
    onConfirm: (
        startDateKey: String,
        endDateKey: String,
        netPayable: Double,
        aguinaldo: Double,
        vacaciones: Double,
        indemnizacion: Double,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var startDate by remember(run.id) { mutableStateOf(run.startDateKey) }
    var endDate by remember(run.id) { mutableStateOf(run.endDateKey) }
    var netTxt by remember(run.id) { mutableStateOf(formatSalaryFieldValue(run.totalNetPayable)) }
    var agTxt by remember(run.id) { mutableStateOf(formatSalaryFieldValue(run.totalAguinaldoReserve)) }
    var vacTxt by remember(run.id) { mutableStateOf(formatSalaryFieldValue(run.totalVacacionesReserve)) }
    var indTxt by remember(run.id) { mutableStateOf(formatSalaryFieldValue(run.totalIndemnizacionReserve)) }
    var notes by remember(run.id) { mutableStateOf(run.notes) }

    val startMs = HrManagementEngine.parseDateKeyToStartMillis(startDate.trim(), timeZone)
    val endMs = HrManagementEngine.parseDateKeyToEndMillis(endDate.trim(), timeZone)
    val datesValid = startMs != null && endMs != null && startMs <= endMs
    val conflicts = if (datesValid) {
        HrManagementEngine.findOverlappingPayrollRuns(
            category = run.categoryEnum,
            startDateKey = startDate.trim(),
            endDateKey = endDate.trim(),
            existingRuns = allSavedRuns,
            timeZone = timeZone,
            excludeRunId = run.id
        )
    } else emptyList()

    val newNet = netTxt.toDoubleOrNull() ?: -1.0
    val newAg = agTxt.toDoubleOrNull() ?: -1.0
    val newVac = vacTxt.toDoubleOrNull() ?: -1.0
    val newInd = indTxt.toDoubleOrNull() ?: -1.0
    val amountsValid = newNet >= 0.0 && newAg >= 0.0 && newVac >= 0.0 && newInd >= 0.0
    val newReserve = (newAg.coerceAtLeast(0.0) + newVac.coerceAtLeast(0.0) + newInd.coerceAtLeast(0.0))
    val newCajaTotal = newNet.coerceAtLeast(0.0) + newReserve
    val cajaDelta = newCajaTotal - run.effectiveTotalCajaDeducted

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hr_edit_payroll_dialog"),
        title = {
            Column {
                Text("Modificar Nómina (${run.folioNumber})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = "${run.categoryEnum.labelEs} • Exclusivo Gerencia / Dueño",
                    style = MaterialTheme.typography.labelSmall,
                    color = InfoBlue
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Desde") },
                        isError = startMs == null || (endMs != null && startMs > endMs),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Hasta") },
                        isError = endMs == null || (startMs != null && startMs > endMs),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (conflicts.isNotEmpty()) {
                    Text(
                        text = "Conflicto con ${conflicts.first().folioNumber} (${conflicts.first().startDateKey} al ${conflicts.first().endDateKey}).",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskRed,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedTextField(
                    value = netTxt,
                    onValueChange = { netTxt = sanitizeDecimalInput(it) },
                    label = { Text("Total Neto Pagado (C$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = agTxt,
                        onValueChange = { agTxt = sanitizeDecimalInput(it) },
                        label = { Text("Aguinaldo") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vacTxt,
                        onValueChange = { vacTxt = sanitizeDecimalInput(it) },
                        label = { Text("Vacaciones") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = indTxt,
                        onValueChange = { indTxt = sanitizeDecimalInput(it) },
                        label = { Text("Indemniz.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Motivo / Nota de modificación") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Nuevo Fondo Liq.: ${formatMoney(newReserve)} • Total Caja: ${formatMoney(newCajaTotal)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (cajaDelta >= 0.0) {
                                "Ajuste en Caja: -${formatMoney(cajaDelta)} adicionales"
                            } else {
                                "Reintegro a Caja: +${formatMoney(-cajaDelta)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cajaDelta >= 0.0) RiskAmber else RiskGreen
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = datesValid && conflicts.isEmpty() && amountsValid,
                onClick = {
                    onConfirm(startDate.trim(), endDate.trim(), newNet, newAg, newVac, newInd, notes.trim())
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_edit_payroll_confirm_btn")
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
 * Executive-only (Gerencia / Dueño) confirmation dialog to delete a generated payroll run,
 * reversing its Caja deduction and Liquidation Fund reserve accrual.
 */
@Composable
fun HrDeletePayrollRunDialog(
    run: HrPayrollRunEntity,
    onConfirm: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember(run.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hr_delete_payroll_dialog"),
        title = {
            Text(
                text = "Eliminar Nómina ${run.folioNumber}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = RiskRed
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${run.categoryEnum.labelEs} • ${run.startDateKey} al ${run.endDateKey} (${run.employeeCount} colaboradores)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = RiskRedContainer,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, RiskRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "• Reintegro a Caja: +${formatMoney(run.effectiveTotalCajaDeducted)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RiskRed
                        )
                        Text(
                            text = "• Reversa Fondo Liquidaciones: -${formatMoney(run.totalLiquidationCajaReserve)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RiskRed
                        )
                        Text(
                            text = "• Las fechas quedarán liberadas para volver a generar nómina.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo de eliminación (auditoría)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_delete_payroll_confirm_btn")
            ) {
                Text("Eliminar y Revertir", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
