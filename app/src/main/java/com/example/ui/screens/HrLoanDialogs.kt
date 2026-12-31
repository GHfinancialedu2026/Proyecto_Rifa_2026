package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.HrLoanFundMovementEntity
import com.example.data.local.InternalLoanEntity
import com.example.data.local.LoanRepaymentMode
import com.example.data.local.PayrollReceiptEntity
import com.example.data.local.UserEntity
import com.example.data.repository.CajaToLoanFundDebitReport
import com.example.data.repository.HrLoanEngine
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.LoanPaymentKind
import com.example.ui.components.formatMoney
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskRed
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun HrRecordLoanPaymentDialog(
    loan: InternalLoanEntity,
    onDismiss: () -> Unit,
    onConfirm: (
        paymentKind: LoanPaymentKind,
        capitalAmount: Double,
        interestAmount: Double,
        periodLabel: String,
        notes: String
    ) -> Unit
) {
    val defaultKind = if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
        LoanPaymentKind.INTEREST_ONLY
    } else {
        LoanPaymentKind.PERIODIC_INSTALLMENT
    }
    var selectedKind by remember(loan.id) { mutableStateOf(defaultKind) }
    var capitalTxt by remember(loan.id) {
        mutableStateOf(
            if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) "0"
            else "%.2f".format(Locale.US, loan.installmentCapital.coerceAtMost(loan.remainingBalance))
        )
    }
    var interestTxt by remember(loan.id) {
        mutableStateOf("%.2f".format(Locale.US, loan.installmentInterest))
    }
    var periodTxt by remember(loan.id) { mutableStateOf("Pago ${loan.frequencyEnum.labelEs}") }
    var notesTxt by remember(loan.id) { mutableStateOf("") }

    fun applyKindPreset(kind: LoanPaymentKind) {
        selectedKind = kind
        when (kind) {
            LoanPaymentKind.PERIODIC_INSTALLMENT -> {
                if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                    capitalTxt = "0"
                    interestTxt = "%.2f".format(Locale.US, loan.installmentInterest)
                } else {
                    val cap = loan.installmentCapital.coerceAtMost(loan.remainingBalance)
                    val intr = loan.installmentInterest.coerceAtMost((loan.remainingBalance - cap).coerceAtLeast(0.0))
                    capitalTxt = "%.2f".format(Locale.US, cap)
                    interestTxt = "%.2f".format(Locale.US, intr)
                }
            }
            LoanPaymentKind.INTEREST_ONLY -> {
                capitalTxt = "0"
                interestTxt = "%.2f".format(Locale.US, loan.installmentInterest)
            }
            LoanPaymentKind.CAPITAL_ONLY -> {
                val cap = if (loan.installmentCapital > 0.0) {
                    loan.installmentCapital.coerceAtMost(loan.remainingBalance)
                } else {
                    HrManagementEngine.roundMoney(loan.remainingBalance / loan.effectiveDurationPeriods.coerceAtLeast(1))
                }
                capitalTxt = "%.2f".format(Locale.US, cap)
                interestTxt = "0"
            }
            LoanPaymentKind.FULL_PAYOFF -> {
                if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                    capitalTxt = "%.2f".format(Locale.US, loan.remainingBalance)
                    interestTxt = "0"
                } else {
                    val pendCap = (loan.principalAmount - loan.totalCapitalPaid).coerceIn(0.0, loan.remainingBalance)
                    val pendInt = (loan.remainingBalance - pendCap).coerceAtLeast(0.0)
                    capitalTxt = "%.2f".format(Locale.US, pendCap)
                    interestTxt = "%.2f".format(Locale.US, pendInt)
                }
            }
        }
    }

    val capVal = capitalTxt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val intVal = interestTxt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalVal = HrManagementEngine.roundMoney(capVal + intVal)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Payments, contentDescription = null, tint = RiskGreen)
                Text("Registrar Pago / Abono", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("${loan.employeeName} • ${loan.displayFolio}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Modalidad: ${loan.repaymentModeEnum.shortLabelEs} • ${loan.frequencyEnum.labelEs} (${loan.interestRatePct}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Saldo pendiente:", style = MaterialTheme.typography.bodySmall)
                            Text(
                                formatMoney(loan.remainingBalance),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = BurnishedGold
                            )
                        }
                    }
                }

                Text("Tipo de Pago:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedKind == LoanPaymentKind.PERIODIC_INSTALLMENT,
                        onClick = { applyKindPreset(LoanPaymentKind.PERIODIC_INSTALLMENT) },
                        label = { Text("Cuota", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_pay_kind_periodic")
                    )
                    FilterChip(
                        selected = selectedKind == LoanPaymentKind.INTEREST_ONLY,
                        onClick = { applyKindPreset(LoanPaymentKind.INTEREST_ONLY) },
                        label = { Text("Solo Interés", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_pay_kind_interest")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedKind == LoanPaymentKind.CAPITAL_ONLY,
                        onClick = { applyKindPreset(LoanPaymentKind.CAPITAL_ONLY) },
                        label = { Text("Abono Capital", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_pay_kind_capital")
                    )
                    FilterChip(
                        selected = selectedKind == LoanPaymentKind.FULL_PAYOFF,
                        onClick = { applyKindPreset(LoanPaymentKind.FULL_PAYOFF) },
                        label = { Text("Saldar Total", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_pay_kind_full")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = capitalTxt,
                        onValueChange = { capitalTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Abono Capital (C$)") },
                        enabled = selectedKind != LoanPaymentKind.INTEREST_ONLY,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("loan_pay_capital_input")
                    )
                    OutlinedTextField(
                        value = interestTxt,
                        onValueChange = { interestTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Interés (C$)") },
                        enabled = selectedKind != LoanPaymentKind.CAPITAL_ONLY,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("loan_pay_interest_input")
                    )
                }

                OutlinedTextField(
                    value = periodTxt,
                    onValueChange = { periodTxt = it },
                    label = { Text("Periodo / Quincena / Semana") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loan_pay_period_input")
                )
                OutlinedTextField(
                    value = notesTxt,
                    onValueChange = { notesTxt = it },
                    label = { Text("Notas (Opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    color = RiskGreen.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total a Ingresar a Caja Chica:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            formatMoney(totalVal),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = totalVal > 0.005,
                onClick = { onConfirm(selectedKind, capVal, intVal, periodTxt, notesTxt) },
                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("loan_pay_confirm_btn")
            ) {
                Text("Registrar Pago")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun HrTransferCajaToLoanFundDialog(
    cajaBalance: Double,
    loanFundBalance: Double,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, reason: String) -> Unit
) {
    var amountTxt by remember { mutableStateOf("2000") }
    var reasonTxt by remember { mutableStateOf("Reposición de fondos para administración de préstamos RRHH") }
    val amountVal = amountTxt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val valid = amountVal > 0.0 && amountVal <= cajaBalance

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = ImperialTeal)
                Text("Debitar Finanzas de Caja", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Disponible en Caja:", style = MaterialTheme.typography.bodySmall)
                            Text(formatMoney(cajaBalance), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = ImperialTeal)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Fondo Préstamos actual:", style = MaterialTheme.typography.bodySmall)
                            Text(formatMoney(loanFundBalance), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = RiskGreen)
                        }
                    }
                }
                OutlinedTextField(
                    value = amountTxt,
                    onValueChange = { amountTxt = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Monto a Debitar de Caja (C$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_caja_debit_amount_input")
                )
                OutlinedTextField(
                    value = reasonTxt,
                    onValueChange = { reasonTxt = it },
                    label = { Text("Concepto / Motivo del Débito") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_caja_debit_reason_input")
                )
                if (amountVal > cajaBalance) {
                    Text(
                        "El monto excede el saldo disponible en Finanzas de Caja.",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskRed,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        "Al confirmar se creará el egreso en Caja, se acreditará a Caja Chica de Préstamos y se generará el Reporte de Débito imprimible/PDF.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { onConfirm(amountVal, reasonTxt) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_caja_debit_confirm_btn")
            ) {
                Text("Debitar y Generar Reporte")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun HrCajaLoanDebitReportDialog(
    report: CajaToLoanFundDebitReport,
    timeZone: TimeZone,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
    }
    val reportLines = remember(report, timeZone) {
        HrLoanEngine.buildCajaDebitReportLines(report, timeZone)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = ImperialTeal)
                Text("Reporte de Débito de Caja", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Folio: ${report.folioNumber}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = ImperialTeal)
                        Text("Fecha: ${dateFmt.format(Date(report.createdAt))}", style = MaterialTheme.typography.labelSmall)
                        Text("Destino: Administración de Préstamos RRHH", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("MONTO DEBITADO:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                formatMoney(report.amountDebited),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed
                            )
                        }
                    }
                }
                Text("Ejecutado por: ${report.actorName} (${report.actorRole})", style = MaterialTheme.typography.bodySmall)
                if (report.linkedLoanFolio.isNotBlank()) {
                    Text("Préstamo asociado: ${report.linkedLoanFolio} • ${report.beneficiaryName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
                Text("Concepto: ${report.reason}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Caja anterior → nueva:", style = MaterialTheme.typography.labelSmall)
                    Text(
                        "${formatMoney(report.previousCajaBalance)} → ${formatMoney(report.newCajaBalance)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fondo Préstamos ant. → nuevo:", style = MaterialTheme.typography.labelSmall)
                    Text(
                        "${formatMoney(report.previousLoanFundBalance)} → ${formatMoney(report.newLoanFundBalance)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = RiskGreen
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.printGeneralReport(
                                printContext = context,
                                title = "REPORTE DE DÉBITO DE CAJA -> PRÉSTAMOS",
                                subtitle = "Folio ${report.folioNumber} • ${dateFmt.format(Date(report.createdAt))}",
                                lines = reportLines,
                                footer = "Departamento de Finanzas de Caja / RRHH Préstamos"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_debit_report_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            viewModel.shareGeneralReportAsPdf(
                                context = context,
                                title = "REPORTE DE DÉBITO DE CAJA -> PRÉSTAMOS",
                                subtitle = "Folio ${report.folioNumber} • ${dateFmt.format(Date(report.createdAt))}",
                                lines = reportLines,
                                footer = "Departamento de Finanzas de Caja / RRHH Préstamos",
                                filePrefix = "debito_caja_prestamos_${report.folioNumber}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_debit_report_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
fun HrLoanStatementDialog(
    loan: InternalLoanEntity,
    employee: UserEntity?,
    movements: List<HrLoanFundMovementEntity>,
    receipts: List<PayrollReceiptEntity>,
    timeZone: TimeZone,
    viewModel: MainViewModel,
    hrActorName: String = "",
    hrActorRole: String = "",
    onOpenDisbursementReceipt: ((InternalLoanEntity) -> Unit)? = null,
    onOpenPaymentReceipt: ((com.example.data.repository.LoanPaymentReceiptData) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val installmentRows = remember(loan, movements, receipts, timeZone) {
        HrLoanEngine.buildLoanInstallmentStatusRows(loan, movements, receipts, timeZone)
    }
    val deductionRows = remember(loan, receipts, movements, timeZone) {
        HrLoanEngine.buildSellerDeductionRows(loan, receipts, movements, timeZone)
    }
    val reportLines = remember(loan, employee, movements, receipts, timeZone) {
        HrLoanEngine.buildLoanStatementReportLines(loan, employee, movements, receipts, timeZone)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = ImperialTeal)
                Text("Estado de Cuenta de Préstamo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("${loan.employeeName} (${loan.displayFolio})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${loan.frequencyEnum.labelEs} • ${loan.effectiveDurationPeriods} cuotas • ${loan.interestRatePct}% • ${loan.repaymentModeEnum.shortLabelEs}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Capital otorgado:", style = MaterialTheme.typography.bodySmall)
                            Text(formatMoney(loan.principalAmount), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Capital abonado:", style = MaterialTheme.typography.bodySmall)
                            Text(formatMoney(loan.totalCapitalPaid), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = RiskGreen)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Intereses pagados:", style = MaterialTheme.typography.bodySmall)
                            Text(formatMoney(loan.totalInterestPaid), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = ImperialTeal)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("SALDO PENDIENTE:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                            Text(
                                formatMoney(loan.remainingBalance),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (loan.remainingBalance > 0.01) BurnishedGold else RiskGreen
                            )
                        }
                    }
                }

                // Installment Schedule List (# Cuota | Fecha | Cantidad | Estado: Cancelado / Pendiente)
                LoanInstallmentStatusListTable(
                    installments = installmentRows,
                    testTagPrefix = "loan_stmt_dialog_${loan.id}",
                    onEmitInstallmentReceipt = if (onOpenPaymentReceipt != null) { inst ->
                        val receiptData = HrLoanEngine.buildReceiptDataForInstallment(
                            loan = loan,
                            employee = employee,
                            installment = inst,
                            fallbackActorName = hrActorName,
                            fallbackActorRole = hrActorRole
                        )
                        onOpenPaymentReceipt(receiptData)
                    } else null
                )

                // Official Receipts Quick Actions (Grant Receipt + Full Cancellation Certificate)
                if (onOpenDisbursementReceipt != null || (loan.isSettled && onOpenPaymentReceipt != null)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (onOpenDisbursementReceipt != null) {
                            OutlinedButton(
                                onClick = { onOpenDisbursementReceipt(loan) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("loan_stmt_disbursement_receipt_btn")
                            ) {
                                Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp), tint = ImperialTeal)
                                Spacer(Modifier.width(6.dp))
                                Text("Recibido de Otorgamiento (Firmas)", maxLines = 1)
                            }
                        }
                        if (loan.isSettled && onOpenPaymentReceipt != null) {
                            Button(
                                onClick = {
                                    val cancelData = HrLoanEngine.buildCancellationReceiptDataForSettledLoan(
                                        loan = loan,
                                        employee = employee,
                                        movements = movements,
                                        receipts = receipts,
                                        fallbackActorName = hrActorName,
                                        fallbackActorRole = hrActorRole,
                                        timeZone = timeZone
                                    )
                                    onOpenPaymentReceipt(cancelData)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("loan_stmt_cancellation_receipt_btn")
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Emitir Recibo de Cancelación Total", maxLines = 1)
                            }
                        }
                    }
                }

                if (deductionRows.isNotEmpty()) {
                    Text(
                        "Historial de Pagos y Deducciones (${deductionRows.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    deductionRows.forEach { row ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${row.dateLabel} • ${row.periodLabel}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        formatMoney(row.totalAmount),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = RiskGreen
                                    )
                                }
                                Text(
                                    "${row.sourceLabel} • Cap: ${formatMoney(row.capitalAmount)} • Int: ${formatMoney(row.interestAmount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.printGeneralReport(
                                printContext = context,
                                title = "ESTADO DE CUENTA DE PRÉSTAMO",
                                subtitle = "${loan.employeeName} • ${loan.displayFolio}",
                                lines = reportLines,
                                footer = "RRHH • Administración de Préstamos Internos"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_statement_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            viewModel.shareGeneralReportAsPdf(
                                context = context,
                                title = "ESTADO DE CUENTA DE PRÉSTAMO",
                                subtitle = "${loan.employeeName} • ${loan.displayFolio}",
                                lines = reportLines,
                                footer = "RRHH • Administración de Préstamos Internos",
                                filePrefix = "estado_cuenta_${loan.displayFolio}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_statement_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cerrar")
            }
        }
    )
}
