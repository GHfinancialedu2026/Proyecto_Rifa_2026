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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.HrAguinaldoVacacionesAccrual
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.TimeZone

/**
 * Full-featured Aguinaldo & Vacaciones detail + liquidation dialog for a user in RRHH -> Usuarios.
 * - Computes accrued Aguinaldo and Vacaciones up to today (or any chosen cutoff date) based on:
 *   1. Average pay (average monthly / daily pay)
 *   2. Elapsed time starting from the FIRST DAY AFTER the last day each benefit was liquidated
 *      (or the user's hire date if never previously liquidated)
 * - Allows RRHH / Gerencia / Dueño to liquidate Aguinaldo, Vacaciones, or Both and persist the record,
 *   automatically resetting the starting date for the next accrual cycle to (cutoffDate + 1 day).
 * - Displays the full chronological history of saved settlements with printable receipts.
 */
@Composable
fun HrAguinaldoVacacionesDialog(
    user: UserEntity,
    uiState: MainUiState,
    actor: UserEntity,
    timeZone: TimeZone,
    serverNowMillis: Long,
    onSettleBenefits: (
        benefitType: HrBenefitSettlementType,
        cutoffDateKey: String,
        averageMonthlyPay: Double,
        averageDailyPay: Double,
        aguinaldoAmount: Double,
        vacacionesAmount: Double,
        notes: String
    ) -> Unit,
    onPrintSettlement: (HrBenefitSettlementEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val canSettle = actor.roleEnum == UserRole.HR || actor.roleEnum.isExecutive
    val todayKey = remember(serverNowMillis, timeZone) {
        HrManagementEngine.dayKeyOf(serverNowMillis, timeZone)
    }

    var showSettleForm by remember(user.id) { mutableStateOf(false) }
    var selectedType by remember(user.id) { mutableStateOf(HrBenefitSettlementType.BOTH) }
    var cutoffDateKey by remember(user.id, todayKey) { mutableStateOf(todayKey) }
    var notesTxt by remember(user.id) { mutableStateOf("") }

    // Live accrual as of today
    val liveAccrual: HrAguinaldoVacacionesAccrual = remember(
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

    // Live preview for the selected settlement cutoff date
    val parsedCutoffValid = remember(cutoffDateKey, timeZone) {
        HrManagementEngine.parseDateKeyToEndMillis(cutoffDateKey.trim(), timeZone) != null
    }
    val settlePreview: HrAguinaldoVacacionesAccrual? = remember(
        showSettleForm,
        cutoffDateKey,
        parsedCutoffValid,
        user,
        uiState.scopedHrBenefitSettlements,
        uiState.scopedTickets,
        uiState.scopedPayrollReceipts,
        uiState.scopedHrHolidays
    ) {
        if (!showSettleForm || !parsedCutoffValid) {
            null
        } else {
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
                asOfDateKeyOverride = cutoffDateKey.trim(),
                timeZone = timeZone
            )
        }
    }

    val previewError: String? = remember(showSettleForm, parsedCutoffValid, cutoffDateKey, selectedType, liveAccrual) {
        if (!showSettleForm) return@remember null
        val cleanKey = cutoffDateKey.trim()
        if (!parsedCutoffValid) return@remember "Formato de fecha inválido (use AAAA-MM-DD)."
        if (cleanKey < liveAccrual.hireDateKey) {
            return@remember "La fecha de corte no puede ser anterior al ingreso (${HrManagementEngine.formatDisplayDateKey(liveAccrual.hireDateKey, timeZone)})."
        }
        if (selectedType.includesAguinaldo && cleanKey < liveAccrual.aguinaldoStartDateKey) {
            return@remember "Aguinaldo ya liquidado hasta ${HrManagementEngine.formatDisplayDateKey(liveAccrual.lastAguinaldoSettledEndDateKey ?: liveAccrual.hireDateKey, timeZone)}. Nuevo ciclo inicia ${HrManagementEngine.formatDisplayDateKey(liveAccrual.aguinaldoStartDateKey, timeZone)}."
        }
        if (selectedType.includesVacaciones && cleanKey < liveAccrual.vacacionesStartDateKey) {
            return@remember "Vacaciones ya liquidadas hasta ${HrManagementEngine.formatDisplayDateKey(liveAccrual.lastVacacionesSettledEndDateKey ?: liveAccrual.hireDateKey, timeZone)}. Nuevo ciclo inicia ${HrManagementEngine.formatDisplayDateKey(liveAccrual.vacacionesStartDateKey, timeZone)}."
        }
        null
    }

    val previewAgAmount = if (selectedType.includesAguinaldo) settlePreview?.aguinaldoGeneratedAmount ?: 0.0 else 0.0
    val previewVacAmount = if (selectedType.includesVacaciones) settlePreview?.vacacionesGeneratedAmount ?: 0.0 else 0.0
    val previewTotalAmount = HrManagementEngine.roundMoney(previewAgAmount + previewVacAmount)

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
                .testTag("hr_aguin_vac_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(MidnightNavy, ImperialTeal)))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aguinaldo y Vacaciones",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "${user.fullName} • ${user.roleEnum.labelEs} • ${user.compensationDisplayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("hr_aguin_vac_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar aguinaldo y vacaciones", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Average Pay & Reference Info Card
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Promedio de Pago (Base de Cálculo)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Al ${HrManagementEngine.formatDisplayDateKey(liveAccrual.asOfDateKey, timeZone)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HrCompactBenefitMetricBox(
                                    label = "Promedio Mensual",
                                    value = formatMoney(liveAccrual.averageMonthlyPay),
                                    accent = InfoBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                HrCompactBenefitMetricBox(
                                    label = "Promedio Diario",
                                    value = formatMoney(liveAccrual.averageDailyPay),
                                    accent = ImperialTeal,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = "Base: ${liveAccrual.payAverageSourceLabel} • Ingreso: ${HrManagementEngine.formatDisplayDateKey(liveAccrual.hireDateKey, timeZone)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 2. Aguinaldo Accrued Card
                    HrBenefitAccrualCard(
                        title = "Aguinaldo Generado hasta Hoy",
                        accent = RiskGreen,
                        amount = liveAccrual.aguinaldoGeneratedAmount,
                        equivalentDays = liveAccrual.aguinaldoEquivalentDays,
                        elapsedDays = liveAccrual.aguinaldoElapsedDays,
                        elapsedMonths = liveAccrual.aguinaldoElapsedMonths,
                        startDateDisplay = HrManagementEngine.formatDisplayDateKey(liveAccrual.aguinaldoStartDateKey, timeZone),
                        lastSettledEndDisplay = liveAccrual.lastAguinaldoSettledEndDateKey?.let {
                            HrManagementEngine.formatDisplayDateKey(it, timeZone)
                        },
                        lastSettlementFolio = liveAccrual.lastAguinaldoSettlementFolio,
                        testTag = "hr_aguin_accrual_card"
                    )

                    // 3. Vacaciones Accrued Card
                    HrBenefitAccrualCard(
                        title = "Vacaciones Generadas hasta Hoy",
                        accent = InfoBlue,
                        amount = liveAccrual.vacacionesGeneratedAmount,
                        equivalentDays = liveAccrual.vacacionesEquivalentDays,
                        elapsedDays = liveAccrual.vacacionesElapsedDays,
                        elapsedMonths = liveAccrual.vacacionesElapsedMonths,
                        startDateDisplay = HrManagementEngine.formatDisplayDateKey(liveAccrual.vacacionesStartDateKey, timeZone),
                        lastSettledEndDisplay = liveAccrual.lastVacacionesSettledEndDateKey?.let {
                            HrManagementEngine.formatDisplayDateKey(it, timeZone)
                        },
                        lastSettlementFolio = liveAccrual.lastVacacionesSettlementFolio,
                        testTag = "hr_vac_accrual_card"
                    )

                    // Combined Summary Strip
                    Surface(
                        color = MidnightNavy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BurnishedGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "TOTAL ACUMULADO (AGUIN. + VAC.)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BurnishedGold
                                )
                                Text(
                                    text = "Calculado desde el día siguiente a la última liquidación",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                            Text(
                                text = formatMoney(liveAccrual.combinedGeneratedAmount),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }

                    // 4. Liquidate Aguinaldo / Vacaciones Action & Inline Form
                    if (canSettle) {
                        if (!showSettleForm) {
                            Button(
                                onClick = {
                                    cutoffDateKey = todayKey
                                    notesTxt = ""
                                    selectedType = HrBenefitSettlementType.BOTH
                                    showSettleForm = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BurnishedGold,
                                    contentColor = DeepInkText
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_open_settle_benefits_btn")
                            ) {
                                Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Liquidar Aguinaldo / Vacaciones", fontWeight = FontWeight.ExtraBold)
                            }
                        } else {
                            OutlinedCard(
                                border = BorderStroke(1.5.dp, BurnishedGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hr_settle_benefits_form")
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
                                        Text(
                                            text = "Registrar Liquidación",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        TextButton(
                                            onClick = { showSettleForm = false },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Cancelar")
                                        }
                                    }

                                    // Benefit selector chips
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            HrBenefitSettlementType.BOTH to "Ambos",
                                            HrBenefitSettlementType.AGUINALDO to "Aguinaldo",
                                            HrBenefitSettlementType.VACACIONES to "Vacaciones"
                                        ).forEach { (type, shortLabel) ->
                                            FilterChip(
                                                selected = selectedType == type,
                                                onClick = { selectedType = type },
                                                label = {
                                                    Text(
                                                        text = shortLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("hr_settle_type_${type.name.lowercase()}")
                                            )
                                        }
                                    }

                                    SystemCalendarDateButton(
                                        label = "Liquidar hasta fecha",
                                        dateKey = cutoffDateKey,
                                        onDateSelected = { cutoffDateKey = it },
                                        timeZone = timeZone,
                                        dialogTitle = "Seleccionar Fecha de Corte",
                                        isError = !parsedCutoffValid,
                                        supportingText = if (parsedCutoffValid) {
                                            val nextDay = HrManagementEngine.nextDayKey(cutoffDateKey.trim(), timeZone)
                                            "El próximo conteo iniciará el ${HrManagementEngine.formatDisplayDateKey(nextDay, timeZone)} (día siguiente)."
                                        } else {
                                            "Seleccione una fecha válida en el calendario."
                                        },
                                        testTag = "hr_settle_cutoff_date_input",
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (previewError != null) {
                                        Surface(
                                            color = RiskRed.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, RiskRed),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                                Text(
                                                    text = previewError,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = RiskRed
                                                )
                                            }
                                        }
                                    } else if (settlePreview != null) {
                                        Surface(
                                            color = RiskGreen.copy(alpha = 0.10f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (selectedType.includesAguinaldo) {
                                                    HrKeyValueRow(
                                                        "Aguinaldo (${settlePreview.aguinaldoElapsedDays} días • ${"%.1f".format(settlePreview.aguinaldoEquivalentDays)} d. pago)",
                                                        formatMoney(previewAgAmount),
                                                        RiskGreen
                                                    )
                                                }
                                                if (selectedType.includesVacaciones) {
                                                    HrKeyValueRow(
                                                        "Vacaciones (${settlePreview.vacacionesElapsedDays} días • ${"%.1f".format(settlePreview.vacacionesEquivalentDays)} d. pago)",
                                                        formatMoney(previewVacAmount),
                                                        InfoBlue
                                                    )
                                                }
                                                HorizontalDivider()
                                                HrKeyValueRow(
                                                    "TOTAL A LIQUIDAR",
                                                    formatMoney(previewTotalAmount),
                                                    RiskGreen,
                                                    bold = true
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = notesTxt,
                                        onValueChange = { notesTxt = it },
                                        label = { Text("Observación / Referencia (opcional)") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("hr_settle_notes_input")
                                    )

                                    Button(
                                        onClick = {
                                            val preview = settlePreview ?: return@Button
                                            onSettleBenefits(
                                                selectedType,
                                                cutoffDateKey.trim(),
                                                preview.averageMonthlyPay,
                                                preview.averageDailyPay,
                                                previewAgAmount,
                                                previewVacAmount,
                                                notesTxt
                                            )
                                            showSettleForm = false
                                        },
                                        enabled = previewError == null && settlePreview != null,
                                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("hr_confirm_settle_benefits_btn")
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Confirmar Liquidación y Guardar", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }

                    // 5. Saved Settlements History (used as starting point for subsequent accruals)
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Historial de Liquidaciones (${liveAccrual.settlementsHistory.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (liveAccrual.settlementsHistory.isEmpty()) {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Aún no existen liquidaciones registradas de Aguinaldo o Vacaciones. El cálculo actual inicia desde la fecha de ingreso (${HrManagementEngine.formatDisplayDateKey(liveAccrual.hireDateKey, timeZone)}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        liveAccrual.settlementsHistory.forEach { rec ->
                            val nextStartDisplay = HrManagementEngine.formatDisplayDateKey(
                                HrManagementEngine.nextDayKey(rec.periodEndDateKey, timeZone),
                                timeZone
                            )
                            val badgeColor = when (rec.benefitTypeEnum) {
                                HrBenefitSettlementType.AGUINALDO -> RiskGreen
                                HrBenefitSettlementType.VACACIONES -> InfoBlue
                                HrBenefitSettlementType.BOTH -> ImperialTeal
                            }
                            OutlinedCard(
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hr_benefit_settlement_card_${rec.id}")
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                color = badgeColor.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = rec.benefitTypeEnum.labelEs,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = badgeColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = rec.folioNumber,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = formatMoney(rec.totalAmount),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = RiskGreen
                                        )
                                    }
                                    Text(
                                        text = "Liquidado: ${HrManagementEngine.formatDisplayDateKey(rec.periodStartDateKey, timeZone)} al ${HrManagementEngine.formatDisplayDateKey(rec.periodEndDateKey, timeZone)} (${rec.daysSettled} días)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Promedio: ${formatMoney(rec.averageMonthlyPay)}/mes • Aguin: ${formatMoney(rec.aguinaldoAmount)} • Vac: ${formatMoney(rec.vacacionesAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Nuevo punto de partida: $nextStartDisplay",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ImperialTeal
                                            )
                                            Text(
                                                text = "Por: ${rec.processedByName}${if (rec.notes.isNotBlank()) " • ${rec.notes}" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onPrintSettlement(rec) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("hr_print_settlement_${rec.id}")
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = "Imprimir recibo", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Imprimir", style = MaterialTheme.typography.labelSmall)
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
}

@Composable
private fun HrCompactBenefitMetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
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
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HrBenefitAccrualCard(
    title: String,
    accent: Color,
    amount: Double,
    equivalentDays: Double,
    elapsedDays: Int,
    elapsedMonths: Double,
    startDateDisplay: String,
    lastSettledEndDisplay: String?,
    lastSettlementFolio: String?,
    testTag: String
) {
    OutlinedCard(
        border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatMoney(amount),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
            }
            HorizontalDivider()
            HrKeyValueRow(
                "Última liquidación",
                if (lastSettledEndDisplay != null) {
                    "Hasta $lastSettledEndDisplay${lastSettlementFolio?.let { " ($it)" } ?: ""}"
                } else {
                    "Nunca liquidado"
                }
            )
            HrKeyValueRow(
                "Contando desde",
                if (lastSettledEndDisplay != null) "$startDateDisplay (día siguiente)" else "$startDateDisplay (ingreso)",
                ImperialTeal,
                bold = true
            )
            HrKeyValueRow(
                "Tiempo transcurrido",
                "$elapsedDays días (${"%.2f".format(elapsedMonths)} meses) • ${"%.2f".format(equivalentDays)} días generados"
            )
        }
    }
}
