package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ApprovalStatus
import com.example.data.local.UserEntity
import com.example.data.repository.HrLoanEngine
import com.example.ui.components.ReceiptImageHelper
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskRed
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Seller-facing Loan Account Statement & Weekly/Biweekly Payroll Deductions panel
 * shown inside the Seller's Finanzas department.
 */
@Composable
fun SellerLoanStatementPanel(
    user: UserEntity,
    uiState: MainUiState,
    timeZone: TimeZone
) {
    val context = LocalContext.current
    val myLoans = remember(uiState.internalLoans, user.id, user.tenantId) {
        uiState.internalLoans
            .filter { it.tenantId == user.tenantId && it.employeeId == user.id && it.statusEnum != ApprovalStatus.REJECTED }
            .sortedWith(compareByDescending<com.example.data.local.InternalLoanEntity> { it.isActiveOutstanding }.thenByDescending { it.createdAt })
    }

    var selectedLoanId by remember(myLoans) { mutableStateOf(myLoans.firstOrNull()?.id ?: "") }
    val selectedLoan = remember(myLoans, selectedLoanId) {
        myLoans.firstOrNull { it.id == selectedLoanId } ?: myLoans.firstOrNull()
    }
    var pdfFeedback by remember { mutableStateOf<String?>(null) }

    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy", Locale("es", "NI")).apply { this.timeZone = timeZone }
    }

    SystemTitledPanel(
        title = "Estado de Cuenta de Préstamo y Deducciones",
        icon = Icons.Default.ReceiptLong,
        headerColor = if (selectedLoan?.isActiveOutstanding == true) BurnishedGold else ImperialTeal,
        bodySpacing = 8.dp,
        modifier = Modifier.testTag("seller_loan_statement_panel")
    ) {
        if (selectedLoan == null) {
            Text(
                text = "No tienes préstamos internos activos ni históricos registrados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@SystemTitledPanel
        }

        if (myLoans.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(myLoans, key = { it.id }) { ln ->
                    val lbl = if (ln.isActiveOutstanding) "${ln.displayFolio} (Activo)" else "${ln.displayFolio} (Saldado)"
                    FilterChip(
                        selected = selectedLoan.id == ln.id,
                        onClick = { selectedLoanId = ln.id },
                        label = { Text(lbl, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("seller_loan_pick_${ln.id}")
                    )
                }
            }
        }

        val statusLabel: String
        val statusColor = when {
            selectedLoan.isSettled -> {
                statusLabel = "SALDADO"
                RiskGreen
            }
            selectedLoan.isWithoutMovements -> {
                statusLabel = "ACTIVO • SIN MOVIMIENTOS"
                BurnishedGold
            }
            selectedLoan.isActiveOutstanding -> {
                statusLabel = "ACTIVO"
                ImperialTeal
            }
            else -> {
                statusLabel = selectedLoan.statusEnum.labelEs.uppercase()
                BurnishedGold
            }
        }

        // Loan KPI Header Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${selectedLoan.displayFolio} • ${dateFmt.format(Date(selectedLoan.createdAt))}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Frecuencia: ${selectedLoan.frequencyEnum.labelEs} (${selectedLoan.effectiveDurationPeriods}) • Tasa: ${selectedLoan.interestRatePct}% • ${selectedLoan.repaymentModeEnum.shortLabelEs}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                HorizontalDivider()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Capital Original", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(selectedLoan.principalAmount),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Cuota ${selectedLoan.frequencyEnum.labelEs}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(selectedLoan.periodicDeductionAmount),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = RiskRed
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Saldo Pendiente", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(selectedLoan.remainingBalance),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (selectedLoan.remainingBalance > 0.01) BurnishedGold else RiskGreen,
                            modifier = Modifier.testTag("seller_loan_remaining_balance")
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Capital abonado: ${formatMoney(selectedLoan.totalCapitalPaid)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Intereses pagados: ${formatMoney(selectedLoan.totalInterestPaid)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ImperialTeal,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Installment Schedule List (# Cuota | Fecha | Cantidad | Estado: Cancelado / Pendiente)
        val installmentRows = remember(selectedLoan, uiState.payrollReceipts, uiState.scopedHrLoanFundMovements, timeZone) {
            HrLoanEngine.buildLoanInstallmentStatusRows(
                loan = selectedLoan,
                movements = uiState.scopedHrLoanFundMovements,
                receipts = uiState.payrollReceipts,
                timeZone = timeZone
            )
        }
        LoanInstallmentStatusListTable(
            installments = installmentRows,
            testTagPrefix = "seller_loan_stmt_${selectedLoan.id}"
        )

        // Deductions per Quincena / Semana de Pago
        val deductionRows = remember(selectedLoan, uiState.payrollReceipts, uiState.scopedHrLoanFundMovements, timeZone) {
            HrLoanEngine.buildSellerDeductionRows(
                loan = selectedLoan,
                receipts = uiState.payrollReceipts,
                movements = uiState.scopedHrLoanFundMovements,
                timeZone = timeZone
            )
        }

        Text(
            text = "Deducciones por ${selectedLoan.frequencyEnum.labelEs} / Pago (${deductionRows.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        if (deductionRows.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aún no se han aplicado deducciones de quincena o semana a este préstamo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            val tableScroll = rememberScrollState()
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_loan_deductions_table")
            ) {
                Column(modifier = Modifier.horizontalScroll(tableScroll)) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Fecha", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.width(74.dp))
                        Text("Quincena / Semana", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.width(126.dp))
                        Text("Capital", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.End, modifier = Modifier.width(74.dp))
                        Text("Interés", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.End, modifier = Modifier.width(70.dp))
                        Text("Total", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.End, modifier = Modifier.width(78.dp))
                    }
                    deductionRows.forEachIndexed { idx, row ->
                        val bg = if (idx % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        Row(
                            modifier = Modifier
                                .background(bg)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                row.dateLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(74.dp)
                            )
                            Column(modifier = Modifier.width(126.dp).padding(end = 4.dp)) {
                                Text(
                                    row.periodLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    row.sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                formatMoney(row.capitalAmount),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = RiskGreen,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(74.dp)
                            )
                            Text(
                                formatMoney(row.interestAmount),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ImperialTeal,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(70.dp)
                            )
                            Text(
                                "-${formatMoney(row.totalAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(78.dp)
                            )
                        }
                        if (idx < deductionRows.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }

        // Export / Share Seller Loan Statement PDF
        OutlinedButton(
            onClick = {
                val lines = HrLoanEngine.buildLoanStatementReportLines(
                    loan = selectedLoan,
                    employee = user,
                    movements = uiState.scopedHrLoanFundMovements,
                    receipts = uiState.payrollReceipts,
                    timeZone = timeZone
                )
                val res = ReceiptImageHelper.shareGeneralReportAsPdf(
                    context = context,
                    title = "ESTADO DE CUENTA DE PRÉSTAMO",
                    subtitle = "${user.fullName} • ${selectedLoan.displayFolio}",
                    lines = lines,
                    footer = "Consulta Departamento del Vendedor",
                    prefs = uiState.systemPrefs,
                    filePrefix = "mi_prestamo_${selectedLoan.displayFolio}"
                )
                pdfFeedback = res.fold(
                    onSuccess = { "Estado de cuenta PDF generado." },
                    onFailure = { it.message ?: "No se pudo generar el PDF." }
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("seller_loan_statement_pdf_btn")
        ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Descargar / Compartir Estado de Cuenta PDF")
        }

        if (pdfFeedback != null) {
            Text(
                text = pdfFeedback.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = ImperialTeal
            )
        }
    }
}
