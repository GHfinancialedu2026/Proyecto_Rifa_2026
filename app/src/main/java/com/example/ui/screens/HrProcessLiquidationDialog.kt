package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import com.example.data.repository.HrLiquidationPreview
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.TimeZone

/**
 * Dedicated separate window for managing the full liquidation process of a selected active employee:
 * - Calendar-based termination date selection
 * - Contract cancellation motive selection
 * - Transparent calculation base: average of paid salaries + unpaid generated earnings to date
 * - Dedicated Loan Cancellation Discount controls (toggle + total or custom deduction)
 * - Live preview of automatic system impact on Préstamos, Fondo de Liquidación, and Nómina
 */
@Composable
fun HrProcessLiquidationDialog(
    user: UserEntity,
    uiState: MainUiState,
    actor: UserEntity,
    timeZone: TimeZone,
    serverNowMillis: Long,
    onConfirmLiquidation: (preview: HrLiquidationPreview, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    val canLiquidate = actor.roleEnum == UserRole.HR || actor.roleEnum.isExecutive
    val todayKey = remember(serverNowMillis, timeZone.id) {
        HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
    }

    var terminationDateKey by remember(user.id) { mutableStateOf(todayKey) }
    var selectedMotive by remember(user.id) { mutableStateOf(HrLiquidationMotive.DISMISSAL_NO_CAUSE) }
    var applyLoanDiscount by remember(user.id) { mutableStateOf(true) }
    var customLoanDiscountTxt by remember(user.id) { mutableStateOf("") }
    var otherDeductionsTxt by remember(user.id) { mutableStateOf("") }
    var notesTxt by remember(user.id) { mutableStateOf("") }
    var showFinalConfirmDialog by remember(user.id) { mutableStateOf(false) }

    val parsedTermMillis = HrManagementEngine.parseDateKeyToEndMillis(terminationDateKey.trim(), timeZone)
    val effectiveTermMillis = parsedTermMillis ?: serverNowMillis
    val dateFormatValid = parsedTermMillis != null

    val parsedCustomLoanDed = customLoanDiscountTxt.trim().toDoubleOrNull()
    val parsedOtherDed = otherDeductionsTxt.trim().toDoubleOrNull() ?: 0.0

    val preview = remember(
        user,
        effectiveTermMillis,
        selectedMotive,
        applyLoanDiscount,
        parsedCustomLoanDed,
        parsedOtherDed,
        uiState.booths,
        uiState.scopedDraws,
        uiState.scopedTickets,
        uiState.users,
        uiState.scopedSellerNonWorkedShifts,
        uiState.scopedSubstituteShifts,
        uiState.scopedLoans,
        uiState.scopedPayrollReceipts,
        uiState.scopedHrHolidays,
        uiState.scopedHrBenefitOverrides,
        uiState.scopedHrPayrollRuns,
        uiState.scopedHrBenefitSettlements,
        uiState.scopedHrStaffAbsences,
        uiState.scopedRotatorBoothAssignments,
        timeZone.id
    ) {
        HrManagementEngine.computeLiquidationPreview(
            user = user,
            terminationDateMillis = effectiveTermMillis,
            motive = selectedMotive,
            otherDeductions = parsedOtherDed,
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
            hrPayrollRuns = uiState.scopedHrPayrollRuns,
            benefitSettlements = uiState.scopedHrBenefitSettlements,
            staffAbsences = uiState.scopedHrStaffAbsences,
            rotatorAssignments = uiState.scopedRotatorBoothAssignments,
            applyLoanCancellationDiscount = applyLoanDiscount,
            customLoanDeductionAmount = parsedCustomLoanDed,
            timeZone = timeZone
        )
    }

    // Initialize default custom loan discount field when active loans exist
    LaunchedEffect(user.id, preview.totalActiveLoanBalance) {
        if (customLoanDiscountTxt.isBlank() && preview.totalActiveLoanBalance > 0.0) {
            customLoanDiscountTxt = formatSalaryFieldValue(preview.totalActiveLoanBalance)
        }
    }

    val benefitsFromFund = preview.aguinaldoAmount + preview.vacacionesAmount + preview.indemnizacionAmount
    val postLiquidationLoanBalance = (preview.totalActiveLoanBalance - preview.loanDeductionAmount).coerceAtLeast(0.0)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.93f)
                .testTag("hr_process_liquidation_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = MidnightNavy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(MidnightNavy, RiskRed)))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GESTIÓN DE LIQUIDACIÓN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = BurnishedGoldLight
                            )
                            Text(
                                text = user.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Cédula: ${user.idNumber.ifBlank { "No registrada" }} • ${user.roleEnum.labelEs} • ${user.compEnum.labelEs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("hr_proc_liq_close_btn")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cerrar ventana de liquidación",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. Highlighted Net Total Hero Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MidnightNavy,
                        border = BorderStroke(1.5.dp, RiskGreen),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_proc_liq_net_hero")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.horizontalGradient(listOf(MidnightNavy, ImperialTeal)))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TOTAL NETO A LIQUIDAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BurnishedGoldLight
                                )
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = preview.seniorityLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = formatMoney(preview.netLiquidationTotal),
                                style = MaterialTheme.typography.headlineLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Bruto: ${formatMoney(preview.grossLiquidationTotal)} • Préstamos: -${formatMoney(preview.loanDeductionAmount)} • Otras ded.: -${formatMoney(preview.otherDeductionsAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 2
                            )
                        }
                    }

                    // 2. Date & Motive configuration
                    SystemTitledPanel(
                        title = "1. Fecha de Baja y Motivo de Liquidación",
                        subtitle = "Inicio: ${HrManagementEngine.displayDateOf(preview.hireDateMillis, timeZone)} • Puesto: ${preview.boothName}",
                        icon = Icons.Default.EventBusy,
                        headerColor = InfoBlue,
                        bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        bodySpacing = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SystemCalendarDateButton(
                                label = "Fecha de Baja",
                                dateKey = terminationDateKey,
                                onDateSelected = { terminationDateKey = it },
                                timeZone = timeZone,
                                dialogTitle = "Seleccionar Fecha de Baja",
                                isError = !dateFormatValid,
                                testTag = "hr_proc_liq_term_date_btn",
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { terminationDateKey = todayKey },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_proc_liq_today_btn")
                            ) {
                                Text("Hoy")
                            }
                        }

                        Text(
                            text = "Motivo de cancelación:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HrLiquidationMotive.entries.forEach { motive ->
                                FilterChip(
                                    selected = selectedMotive == motive,
                                    onClick = { selectedMotive = motive },
                                    label = { Text(motive.labelEs, maxLines = 1) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_proc_liq_motive_${motive.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // 3. Salary Average + Unpaid Generated Calculation Base
                    SystemTitledPanel(
                        title = "2. Base de Cálculo (Salarios Cancelados + Sin Pagar)",
                        subtitle = preview.calculationBaseSourceLabel,
                        icon = Icons.Default.TrendingUp,
                        headerColor = ImperialTeal,
                        bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        bodySpacing = 5.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HrCompactCountPill(
                                label = "Prom. Cancelado/Mes",
                                value = if (preview.paidSalariesCount > 0) formatMoney(preview.averagePaidMonthlySalary) else "Sin pagos",
                                accent = InfoBlue,
                                modifier = Modifier.weight(1f)
                            )
                            HrCompactCountPill(
                                label = "Base Mensual Liq.",
                                value = formatMoney(preview.calculationBaseMonthlySalary),
                                accent = ImperialTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HrKeyValueRow(
                            label = "Salarios cancelados (${preview.paidSalariesCount} período(s))",
                            value = formatMoney(preview.paidSalariesTotal)
                        )
                        HrKeyValueRow(
                            label = "Generado sin pagar (${preview.unpaidDaysCount} día(s): ${HrManagementEngine.formatDisplayDateKey(preview.unpaidStartDateKey, timeZone)} al ${HrManagementEngine.formatDisplayDateKey(preview.unpaidEndDateKey, timeZone)})",
                            value = formatMoney(preview.pendingSalaryAmount + preview.holidayPayAmount),
                            valueColor = RiskGreen
                        )
                        HrKeyValueRow(
                            label = "Salario Diario Base de Cálculo",
                            value = "${formatMoney(preview.calculationBaseDailySalary)} / día",
                            valueColor = InfoBlue
                        )
                    }

                    // 4. Loan Cancellation Discount Option
                    SystemTitledPanel(
                        title = "3. Descuento por Cancelación de Préstamos",
                        subtitle = if (preview.activeLoans.isEmpty()) {
                            "El colaborador no tiene préstamos activos pendientes"
                        } else {
                            "${preview.activeLoans.size} préstamo(s) activo(s) • Saldo total: ${formatMoney(preview.totalActiveLoanBalance)}"
                        },
                        icon = Icons.Default.RequestQuote,
                        headerColor = if (preview.totalActiveLoanBalance > 0.0) RiskAmber else InfoBlue,
                        bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        bodySpacing = 6.dp
                    ) {
                        if (preview.activeLoans.isEmpty()) {
                            Text(
                                text = "Saldo de préstamos internos: C$ 0.00. No requiere descuento por cancelación.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            preview.activeLoans.forEach { loan ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Préstamo #${loan.id.take(6).uppercase()} • Capital ${formatMoney(loan.principalAmount)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${loan.totalInstallments} cuotas • Interés ${loan.interestRatePct}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "Saldo: ${formatMoney(loan.remainingBalance)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = RiskRed
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Aplicar descuento cancelación de préstamos",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = applyLoanDiscount,
                                    onCheckedChange = { checked ->
                                        applyLoanDiscount = checked
                                        if (checked && customLoanDiscountTxt.isBlank()) {
                                            customLoanDiscountTxt = formatSalaryFieldValue(preview.totalActiveLoanBalance)
                                        }
                                    },
                                    modifier = Modifier.testTag("hr_proc_liq_loan_toggle")
                                )
                            }

                            if (applyLoanDiscount) {
                                OutlinedTextField(
                                    value = customLoanDiscountTxt,
                                    onValueChange = { customLoanDiscountTxt = sanitizeDecimalInput(it) },
                                    label = { Text("Monto a descontar de préstamos (máx. ${formatMoney(preview.totalActiveLoanBalance)})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("hr_proc_liq_loan_amount_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = kotlin.math.abs(preview.loanDeductionAmount - preview.totalActiveLoanBalance) < 0.02,
                                        onClick = {
                                            customLoanDiscountTxt = formatSalaryFieldValue(preview.totalActiveLoanBalance)
                                        },
                                        label = { Text("Cancelar Total (${formatMoney(preview.totalActiveLoanBalance)})") },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("hr_proc_liq_loan_full_chip")
                                    )
                                    FilterChip(
                                        selected = preview.loanDeductionAmount <= 0.01,
                                        onClick = {
                                            applyLoanDiscount = false
                                            customLoanDiscountTxt = "0"
                                        },
                                        label = { Text("Sin Descuento") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                                Text(
                                    text = if (postLiquidationLoanBalance <= 0.01) {
                                        "Resultado en Préstamos: CANCELACIÓN TOTAL (Saldo restante C$ 0.00)"
                                    } else {
                                        "Resultado en Préstamos: Abono -${formatMoney(preview.loanDeductionAmount)} • Saldo restante ${formatMoney(postLiquidationLoanBalance)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (postLiquidationLoanBalance <= 0.01) RiskGreen else RiskAmber
                                )
                            }
                        }
                    }

                    // 5. Other Deductions & Notes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = otherDeductionsTxt,
                            onValueChange = { otherDeductionsTxt = sanitizeDecimalInput(it) },
                            label = { Text("Otras deducc. (C$)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hr_proc_liq_other_ded_input")
                        )
                        OutlinedTextField(
                            value = notesTxt,
                            onValueChange = { notesTxt = it },
                            label = { Text("Observaciones") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("hr_proc_liq_notes_input")
                        )
                    }

                    // 6. Complete Economic Breakdown
                    SystemTitledPanel(
                        title = "4. Desglose Económico de Liquidación",
                        subtitle = "Aguinaldo desde ${HrManagementEngine.formatDisplayDateKey(preview.aguinaldoStartDateKey, timeZone)} • Vacaciones desde ${HrManagementEngine.formatDisplayDateKey(preview.vacacionesStartDateKey, timeZone)}",
                        icon = Icons.Default.Calculate,
                        headerColor = RiskGreen,
                        bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        bodySpacing = 4.dp
                    ) {
                        HrKeyValueRow("Salario / Comisión sin pagar", formatMoney(preview.pendingSalaryAmount))
                        HrKeyValueRow("Pago de Feriados pendientes", formatMoney(preview.holidayPayAmount))
                        HrKeyValueRow("Aguinaldo proporcional", formatMoney(preview.aguinaldoAmount))
                        HrKeyValueRow("Vacaciones proporcionales", formatMoney(preview.vacacionesAmount))
                        HrKeyValueRow(
                            label = "Indemnización (Art. 45)",
                            value = formatMoney(preview.indemnizacionAmount),
                            valueColor = if (preview.motive.includesSeverance) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        HrKeyValueRow("SUBTOTAL BRUTO", formatMoney(preview.grossLiquidationTotal))
                        HrKeyValueRow(
                            label = "Desc. Cancelación de Préstamos",
                            value = "-${formatMoney(preview.loanDeductionAmount)}",
                            valueColor = if (preview.loanDeductionAmount > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (preview.otherDeductionsAmount > 0.0) {
                            HrKeyValueRow("Otras Deducciones", "-${formatMoney(preview.otherDeductionsAmount)}", valueColor = RiskRed)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOTAL NETO A PAGAR",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = formatMoney(preview.netLiquidationTotal),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                    }

                    // 7. Automatic System Synchronization Summary Banner
                    Surface(
                        color = InfoBlue.copy(alpha = 0.09f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = InfoBlue, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Actualización Automática del Sistema al Liquidar",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = InfoBlue
                                )
                            }
                            Text(
                                text = "• Préstamos: ${if (preview.loanDeductionAmount > 0.0) "Descuenta -${formatMoney(preview.loanDeductionAmount)} del saldo activo" else "Sin cambios en préstamos"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "• Fondo de Liquidación: Deduce -${formatMoney(benefitsFromFund)} (Ag + Vac + Indem) del fondo en Caja",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "• Nómina: Baja inmediata del colaborador, cierre de recibos pendientes y registro de recibo final liquidado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Footer Actions
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar")
                    }
                    if (canLiquidate) {
                        Button(
                            onClick = { showFinalConfirmDialog = true },
                            enabled = dateFormatValid,
                            colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                            modifier = Modifier
                                .weight(1.6f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_proc_liq_execute_btn")
                        ) {
                            Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Liquidar y Generar Recibido", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showFinalConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showFinalConfirmDialog = false },
            modifier = Modifier.testTag("hr_confirm_liquidation_dialog"),
            title = { Text("Confirmar Liquidación de Contrato", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "¿Confirma liquidar a ${preview.user.fullName} (Cédula: ${preview.user.idNumber.ifBlank { "N/D" }}) con fecha de baja ${HrManagementEngine.displayDateOf(preview.terminationDateMillis, timeZone)}?",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Motivo: ${preview.motive.labelEs}\nTotal Neto a Entregar: ${formatMoney(preview.netLiquidationTotal)}\nDesc. Préstamos: -${formatMoney(preview.loanDeductionAmount)}\nFondo Liquidación: -${formatMoney(benefitsFromFund)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RiskGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Esta acción actualizará Préstamos, Fondo de Liquidación y Nómina, trasladará al colaborador a Usuarios Liquidados y abrirá el Reporte de Recibido para firmar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinalConfirmDialog = false
                        onConfirmLiquidation(preview, notesTxt.trim())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("hr_confirm_liquidation_btn")
                ) {
                    Text("Confirmar Liquidación", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinalConfirmDialog = false }) { Text("Volver") }
            }
        )
    }
}
