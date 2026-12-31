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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CollectionInvoiceEntity
import com.example.data.repository.DeletedPendingInvoiceReport
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Confirmation modal allowing an Administrator (or Executive) to delete an unpaid
 * (`PENDING_COLLECTION`) collection invoice before the Seller has paid it, explicitly
 * detailing every accounting and draw reversal that will take place and generating a
 * deletion report immediately afterward.
 */
@Composable
fun ConfirmDeleteUnpaidInvoiceDialog(
    invoice: CollectionInvoiceEntity,
    onConfirmDelete: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reasonText by remember(invoice.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = "Eliminar factura pendiente",
                tint = RiskRed,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Eliminar Factura Pendiente por Cobrar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "${invoice.invoiceFolio} • ${invoice.boothName} (${invoice.boothCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Vendedor: ${invoice.sellerName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        InvoiceKeyValueRow("Sorteos incluidos:", "${invoice.pendingDrawsCount}", MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow("Ventas / Premios:", "${formatMoney(invoice.totalSales)} / -${formatMoney(invoice.totalPrizes)}", MaterialTheme.colorScheme.onSurface)
                        if (invoice.adminDiscountAmount > 0.0) {
                            InvoiceKeyValueRow("Descuentos Admin:", "-${formatMoney(invoice.adminDiscountAmount)}", RiskRed)
                        }
                        if (invoice.reclaimedPendingPrizesCount > 0) {
                            InvoiceKeyValueRow(
                                "Premios Pend. Requeridos:",
                                "+${formatMoney(invoice.reclaimedPendingPrizesAmount)} (${invoice.reclaimedPendingPrizesCount} bol.)",
                                BurnishedGold
                            )
                        }
                        InvoiceKeyValueRow("Total Factura:", formatMoney(invoice.finalPayableAmount), ImperialTeal, bold = true)
                    }
                }

                Surface(
                    color = RiskRedContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, RiskRed.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Reversión Automática Garantizada:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                        Text(
                            text = "• Los ${invoice.pendingDrawsCount} sorteo(s) del vendedor permanecerán en estado Pendiente por Cobrar.\n" +
                                "• Se eliminan los descuentos registrados en esta factura y su impacto en la comisión operativa.\n" +
                                "• Cualquier premio pendiente requerido regresa a la custodia normal del puesto.\n" +
                                "• Se genera automáticamente el Reporte de Eliminación para auditoría e impresión.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText
                        )
                    }
                }

                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("Motivo de eliminación (Opcional)") },
                    placeholder = { Text("Ej: Error en monto de descuento o sorteo por ajustar") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_pending_invoice_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDelete(reasonText.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RiskRed,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_delete_pending_invoice_btn")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Eliminar y Reportar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Printable Official Report Dialog displayed immediately after deleting an unpaid
 * (`PENDING_COLLECTION`) collection invoice, documenting the cancelled invoice amounts
 * and every accounting/draw/prize reversal performed.
 */
@Composable
fun DeletedPendingInvoiceReportDialog(
    report: DeletedPendingInvoiceReport,
    timeZone: TimeZone,
    onPrintReport: (android.content.Context, DeletedPendingInvoiceReport) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(RiskRed, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AssignmentLate,
                        contentDescription = "Reporte de eliminación",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reporte de Eliminación de Factura",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${report.reportFolio} • Pendiente sin pago",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("deleted_pending_invoice_report_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header Metadata
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        InvoiceKeyValueRow("Factura Eliminada:", report.invoiceFolio, RiskRed, bold = true)
                        InvoiceKeyValueRow("Puesto:", "${report.boothName} (${report.boothCode})", MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow("Vendedor:", report.sellerName, MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow("Régimen:", report.sellerCompensationLabel, ImperialTeal)
                        InvoiceKeyValueRow("Emitida:", fmt.format(Date(report.invoiceCreatedAt)), MaterialTheme.colorScheme.onSurfaceVariant)
                        InvoiceKeyValueRow("Eliminada:", fmt.format(Date(report.deletedAt)), MaterialTheme.colorScheme.onSurfaceVariant)
                        InvoiceKeyValueRow("Eliminada por:", "${report.deletedByName} (${report.deletedByRole.labelEs})", MaterialTheme.colorScheme.onSurface)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                        Text(
                            text = "Motivo: ${report.deletionReason}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Restored Draws Snapshot
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Sorteos Restaurados a Pendiente (${report.restoredDrawsCount})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy
                        )
                        if (report.drawDetails.isEmpty()) {
                            Text(
                                text = report.includedDrawsSummary.ifBlank { "Sin sorteos asociados" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            report.drawDetails.forEach { d ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${d.displayDate} • ${d.drawName} [#${d.winningNumber}]",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "V: ${formatMoney(d.totalSales)} | P: ${formatMoney(d.totalPrizes)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Cancelled Invoice Totals
                Surface(
                    color = RiskRedContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Importes Anulados de la Factura",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                        InvoiceKeyValueRow("Ventas incluidas:", formatMoney(report.totalSales), MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow("Premios incluidos:", "-${formatMoney(report.totalPrizes)}", RiskRed)
                        InvoiceKeyValueRow("Comisión vendedor:", "-${formatMoney(report.sellerCommissionAmount)}", BurnishedGold)
                        if (report.adminDiscountAmount > 0.0) {
                            InvoiceKeyValueRow("Descuentos Admin anulados:", "-${formatMoney(report.adminDiscountAmount)}", RiskRed)
                            if (report.adminDiscountDetail.isNotBlank()) {
                                Text(
                                    text = "Detalle: ${report.adminDiscountDetail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (report.reclaimedPendingPrizesCount > 0) {
                            InvoiceKeyValueRow(
                                "Premios Pend. revertidos:",
                                "+${formatMoney(report.reclaimedPendingPrizesAmount)} (${report.reclaimedPendingPrizesCount} bol.)",
                                ImperialTeal
                            )
                        }
                        if (report.adminNegativeCoverAmount > 0.0) {
                            InvoiceKeyValueRow("Aporte negativo anulado:", formatMoney(report.adminNegativeCoverAmount), RiskRed)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        InvoiceKeyValueRow("Total Factura Anulada:", formatMoney(report.finalPayableAmount), RiskRed, bold = true)
                    }
                }

                // Confirmed Reversal Checklist
                Surface(
                    color = RiskGreenContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, RiskGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = RiskGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Reversión Contable y de Sorteos Confirmada",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                        Text(
                            text = "• Sorteos restaurados a Pendiente: ${report.restoredDrawsCount}\n" +
                                "• Descuentos revertidos: ${report.revertedDiscountsCount} (${formatMoney(report.revertedDiscountsTotal)})\n" +
                                "• Premios pendientes devueltos al puesto: ${report.revertedReclaimedPrizesCount} (${formatMoney(report.revertedReclaimedPrizesTotal)})\n" +
                                "• Contabilidad de Caja y Puesto restaurada sin afectación.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPrintReport(context, report) },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("print_deleted_invoice_report_btn")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Imprimir Reporte", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("close_deleted_invoice_report_btn")
            ) {
                Text("Cerrar")
            }
        }
    )
}
