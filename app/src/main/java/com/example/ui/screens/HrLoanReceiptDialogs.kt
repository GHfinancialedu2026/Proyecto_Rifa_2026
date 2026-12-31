package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.InternalLoanEntity
import com.example.data.local.UserEntity
import com.example.data.repository.CajaToLoanFundDebitReport
import com.example.data.repository.HrLoanEngine
import com.example.data.repository.LoanInstallmentStatusRow
import com.example.data.repository.LoanPaymentReceiptData
import com.example.ui.components.formatMoney
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskGreen
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Reusable structured List/Table of Loan Installments for Account Statements:
 * Columns: # Cuota | Fecha | Cantidad | Estado (Cancelado / Pendiente) | Recibo (optional).
 */
@Composable
fun LoanInstallmentStatusListTable(
    installments: List<LoanInstallmentStatusRow>,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    onEmitInstallmentReceipt: ((LoanInstallmentStatusRow) -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val paidCount = remember(installments) { installments.count { it.isCancelledPaid } }
    val pendingCount = (installments.size - paidCount).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_installments_list"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cuotas del Préstamo (${installments.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = RiskGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Canceladas: $paidCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RiskGreen,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    color = BurnishedGold.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Pendientes: $pendingCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = BurnishedGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (installments.isEmpty()) {
            Surface(
                color = scheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Sin cuotas generadas para este préstamo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(scheme.primary)
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimary,
                            modifier = Modifier.width(28.dp)
                        )
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimary,
                            modifier = Modifier.weight(1.05f)
                        )
                        Text(
                            text = "Cantidad",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimary,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Estado",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(86.dp)
                        )
                        if (onEmitInstallmentReceipt != null) {
                            Spacer(modifier = Modifier.width(40.dp))
                        }
                    }

                    installments.forEachIndexed { idx, row ->
                        val rowBg = if (idx % 2 == 0) scheme.surface else scheme.surfaceVariant.copy(alpha = 0.35f)
                        val statusColor = if (row.isCancelledPaid) RiskGreen else BurnishedGold

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .padding(
                                    start = 8.dp,
                                    end = if (onEmitInstallmentReceipt != null) 2.dp else 8.dp,
                                    top = 6.dp,
                                    bottom = 6.dp
                                )
                                .testTag("${testTagPrefix}_cuota_${row.installmentNumber}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${row.installmentNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = scheme.primary,
                                modifier = Modifier.width(28.dp)
                            )
                            Column(modifier = Modifier.weight(1.05f)) {
                                Text(
                                    text = row.dueDateLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1
                                )
                                if (row.isCancelledPaid && !row.paidDateLabel.isNullOrBlank() && row.paidDateLabel != row.dueDateLabel) {
                                    Text(
                                        text = "Pag: ${row.paidDateLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = formatMoney(row.amount),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (row.isCancelledPaid) RiskGreen else scheme.onSurface,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp)
                            )
                            Surface(
                                color = statusColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.45f)),
                                modifier = Modifier.width(86.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (row.isCancelledPaid) Icons.Default.CheckCircle else Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = row.statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = statusColor,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (onEmitInstallmentReceipt != null) {
                                if (row.isCancelledPaid) {
                                    IconButton(
                                        onClick = { onEmitInstallmentReceipt(row) },
                                        modifier = Modifier.testTag("${testTagPrefix}_cuota_receipt_btn_${row.installmentNumber}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Print,
                                            contentDescription = "Emitir recibo cuota ${row.installmentNumber}",
                                            tint = ImperialTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(48.dp))
                                }
                            }
                        }

                        if (idx < installments.lastIndex) {
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Physical Loan Disbursement Receipt Dialog shown immediately upon creating/granting a loan
 * (and re-printable anytime from Estado de Cuenta).
 * Includes printable/PDF receipt with dual signature blocks: Beneficiary Employee + HR Manager.
 */
@Composable
fun HrLoanDisbursementReceiptDialog(
    loan: InternalLoanEntity,
    employee: UserEntity?,
    hrActorName: String,
    hrActorRole: String,
    timeZone: TimeZone,
    viewModel: MainViewModel,
    cajaDebitReport: CajaToLoanFundDebitReport? = null,
    onOpenCajaDebitReport: ((CajaToLoanFundDebitReport) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
    }
    val schedule = remember(loan, timeZone.id) {
        HrLoanEngine.computeLoanSchedulePreview(
            principal = loan.principalAmount,
            interestRatePct = loan.interestRatePct,
            durationPeriods = loan.effectiveDurationPeriods,
            frequency = loan.frequencyEnum,
            repaymentMode = loan.repaymentModeEnum,
            startDateMillis = loan.createdAt,
            timeZone = timeZone
        )
    }
    val receiptLines = remember(loan, employee, hrActorName, hrActorRole, timeZone.id) {
        HrLoanEngine.buildLoanDisbursementReceiptLines(
            loan = loan,
            employee = employee,
            hrActorName = hrActorName,
            hrActorRole = hrActorRole,
            timeZone = timeZone
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Draw, contentDescription = null, tint = ImperialTeal)
                Text(
                    "Recibido Oficial de Préstamo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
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
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loan_disbursement_receipt_summary")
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
                            Text(
                                text = "Folio: ${loan.displayFolio}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = ImperialTeal
                            )
                            Text(
                                text = dateFmt.format(Date(loan.createdAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Colaborador: ${loan.employeeName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (employee != null) {
                            Text(
                                text = buildString {
                                    append(employee.roleEnum.labelEs)
                                    if (employee.idNumber.isNotBlank()) append(" • Cédula: ${employee.idNumber}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Monto Otorgado (Capital):", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                formatMoney(loan.principalAmount),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Interés (${loan.interestRatePct}%):", style = MaterialTheme.typography.labelSmall)
                            Text(
                                formatMoney(schedule.totalEstimatedInterest),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = BurnishedGold
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total a Pagar (${schedule.durationPeriods} cuotas ${loan.frequencyEnum.labelEs}):", style = MaterialTheme.typography.labelSmall)
                            Text(
                                formatMoney(schedule.totalEstimatedRepayment),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Cuota periódica:", style = MaterialTheme.typography.labelSmall)
                            Text(
                                "${formatMoney(loan.periodicDeductionAmount)} (${loan.repaymentModeEnum.shortLabelEs})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                        }
                    }
                }

                // Physical acceptance & dual signature preview box
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Constancia Física para Firmas",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Yo, ${loan.employeeName}, hago constar haber recibido a entera satisfacción la suma de ${formatMoney(loan.principalAmount)} en concepto de préstamo interno, aceptando las cuotas y fechas pactadas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                HorizontalDivider(thickness = 1.2.dp, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "Firma Colaborador",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    loan.employeeName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                HorizontalDivider(thickness = 1.2.dp, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "Firma Encargado RRHH",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    hrActorName.ifBlank { "Recursos Humanos" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Print & PDF actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.printGeneralReport(
                                printContext = context,
                                title = "RECIBIDO DE PRÉSTAMO INTERNO",
                                subtitle = "${loan.employeeName} • ${loan.displayFolio}",
                                lines = receiptLines,
                                footer = "Constancia física con firma de Colaborador y Encargado RRHH"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_disbursement_receipt_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir Recibido", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.shareGeneralReportAsPdf(
                                context = context,
                                title = "RECIBIDO DE PRÉSTAMO INTERNO",
                                subtitle = "${loan.employeeName} • ${loan.displayFolio}",
                                lines = receiptLines,
                                footer = "Constancia física con firma de Colaborador y Encargado RRHH",
                                filePrefix = "recibido_prestamo_${loan.displayFolio}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_disbursement_receipt_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                }

                if (cajaDebitReport != null && onOpenCajaDebitReport != null) {
                    OutlinedButton(
                        onClick = { onOpenCajaDebitReport(cajaDebitReport) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("loan_disbursement_open_caja_report_btn")
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ver Comprobante de Débito de Caja (${cajaDebitReport.folioNumber})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("loan_disbursement_receipt_close_btn")
            ) {
                Text("Cerrar")
            }
        }
    )
}

/**
 * Printable / PDF Receipt Dialog for BOTH:
 * - Each Installment Payment ("Recibo de Pago de Cuota")
 * - Full Loan Cancellation / Payoff ("Constancia y Recibo de Cancelación de Préstamo")
 */
@Composable
fun HrLoanPaymentOrCancellationReceiptDialog(
    receipt: LoanPaymentReceiptData,
    timeZone: TimeZone,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isCancel = receipt.isLoanCancelledPayoff
    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
    }
    val receiptLines = remember(receipt, timeZone.id) {
        HrLoanEngine.buildLoanPaymentReceiptLines(receipt, timeZone)
    }
    val accent = if (isCancel) RiskGreen else ImperialTeal

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isCancel) Icons.Default.Verified else Icons.Default.ReceiptLong,
                    contentDescription = null,
                    tint = accent
                )
                Text(
                    text = if (isCancel) "Recibo de Cancelación Total" else "Recibo de Pago de Cuota",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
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
                Surface(
                    color = accent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(if (isCancel) "loan_cancellation_receipt_card" else "loan_installment_receipt_card")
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
                            Text(
                                text = "Recibo: ${receipt.receiptFolio}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent
                            )
                            Text(
                                text = dateFmt.format(Date(receipt.paidAtMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${receipt.employeeName} • Préstamo ${receipt.loan.displayFolio}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (isCancel) {
                            Surface(
                                color = RiskGreen,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "PRÉSTAMO CANCELADO / SALDADO • SALDO C$ 0.00",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            val cuotaLabel = if (receipt.installmentNumber != null) {
                                "Cuota #${receipt.installmentNumber} de ${receipt.totalInstallments} • ${receipt.periodLabel}"
                            } else {
                                "${receipt.paymentKind.labelEs} • ${receipt.periodLabel}"
                            }
                            Text(
                                text = cuotaLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Abono a Capital:", style = MaterialTheme.typography.bodySmall)
                            Text(
                                formatMoney(receipt.capitalPaid),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = RiskGreen
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Interés Pagado:", style = MaterialTheme.typography.bodySmall)
                            Text(
                                formatMoney(receipt.interestPaid),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (isCancel) "PAGO FINAL RECIBIDO:" else "TOTAL CUOTA RECIBIDA:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                formatMoney(receipt.totalPaid),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = accent
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                        if (isCancel) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total Capital Pagado:", style = MaterialTheme.typography.labelSmall)
                                Text(formatMoney(receipt.loan.totalCapitalPaid), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total Intereses Pagados:", style = MaterialTheme.typography.labelSmall)
                                Text(formatMoney(receipt.loan.totalInterestPaid), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Saldo Anterior → Nuevo:", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    "${formatMoney(receipt.previousBalance)} → ${formatMoney(receipt.newRemainingBalance)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = BurnishedGold
                                )
                            }
                        }
                    }
                }

                // Signature preview strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isCancel) {
                            Text(
                                text = "Se certifica que el colaborador ha cancelado el 100% del préstamo ${receipt.loan.displayFolio}, quedando completamente solvente con RRHH.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Firma Colaborador", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface)
                                Text("Firma Encargado RRHH", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.printGeneralReport(
                                printContext = context,
                                title = if (isCancel) "CONSTANCIA DE CANCELACIÓN DE PRÉSTAMO" else "RECIBO DE PAGO DE CUOTA",
                                subtitle = "${receipt.employeeName} • ${receipt.receiptFolio}",
                                lines = receiptLines,
                                footer = "RRHH • Departamento de Préstamos Internos"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_payment_receipt_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isCancel) "Imprimir Cancelación" else "Imprimir Recibo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.shareGeneralReportAsPdf(
                                context = context,
                                title = if (isCancel) "CONSTANCIA DE CANCELACIÓN DE PRÉSTAMO" else "RECIBO DE PAGO DE CUOTA",
                                subtitle = "${receipt.employeeName} • ${receipt.receiptFolio}",
                                lines = receiptLines,
                                footer = "RRHH • Departamento de Préstamos Internos",
                                filePrefix = if (isCancel) "cancelacion_prestamo_${receipt.loan.displayFolio}" else "recibo_cuota_${receipt.receiptFolio}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_payment_receipt_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("loan_payment_receipt_close_btn")
            ) {
                Text("Cerrar")
            }
        }
    )
}
