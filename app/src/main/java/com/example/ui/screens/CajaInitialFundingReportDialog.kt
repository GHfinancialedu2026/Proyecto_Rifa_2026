package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CajaInitialFundingInvoiceEntity
import com.example.data.local.CajaInitialFundingStatus
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CajaInitialFundingReportMode(val labelEs: String) {
    INVOICE("Reporte de Factura"),
    RECEIPT("Reporte de Recibido")
}

/**
 * Dual-mode preview & print dialog for Management -> Caja Initial Funding records:
 * - "Reporte de Factura" (`FCI-...`): Official billing document before or after validation.
 * - "Reporte de Recibido" (`RCI-...`): Official receipt report issued upon validation in Caja,
 *   including previous/new Caja balance, digital verification seal, and signature lines.
 */
@Composable
fun CajaInitialFundingReportDialog(
    invoice: CajaInitialFundingInvoiceEntity,
    initialMode: CajaInitialFundingReportMode,
    timeZone: TimeZone,
    onPrintInvoice: (CajaInitialFundingInvoiceEntity) -> Unit,
    onPrintReceipt: (CajaInitialFundingInvoiceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember(invoice.id, initialMode) {
        mutableStateOf(
            if (initialMode == CajaInitialFundingReportMode.RECEIPT && invoice.isValidatedConfirmed) {
                CajaInitialFundingReportMode.RECEIPT
            } else {
                CajaInitialFundingReportMode.INVOICE
            }
        )
    }

    val dateTimeFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }
    val statusColor = when (invoice.statusEnum) {
        CajaInitialFundingStatus.VALIDATED_CONFIRMED -> RiskGreen
        CajaInitialFundingStatus.PENDING_VALIDATION -> RiskAmber
        CajaInitialFundingStatus.CANCELLED -> RiskRed
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 540.dp)
                .fillMaxHeight(0.88f)
                .testTag("caja_initial_funding_report_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = if (mode == CajaInitialFundingReportMode.RECEIPT) RiskGreen else MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (mode == CajaInitialFundingReportMode.RECEIPT) {
                                    "REPORTE DE RECIBIDO — CAJA INICIAL"
                                } else {
                                    "REPORTE DE FACTURA — CAJA INICIAL"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                            )
                            Text(
                                text = if (mode == CajaInitialFundingReportMode.RECEIPT) {
                                    invoice.receiptFolio.ifBlank { invoice.invoiceFolio }
                                } else {
                                    invoice.invoiceFolio
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("caja_init_report_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar reporte",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                // Mode Switcher when Validated (Factura vs Recibido)
                if (invoice.isValidatedConfirmed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = mode == CajaInitialFundingReportMode.INVOICE,
                            onClick = { mode = CajaInitialFundingReportMode.INVOICE },
                            leadingIcon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Reporte Factura") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("caja_init_report_mode_invoice")
                        )
                        FilterChip(
                            selected = mode == CajaInitialFundingReportMode.RECEIPT,
                            onClick = { mode = CajaInitialFundingReportMode.RECEIPT },
                            leadingIcon = { Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Reporte Recibido") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("caja_init_report_mode_receipt")
                        )
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Status & Hero Amount
                    Surface(
                        color = statusColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.25.dp, statusColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = invoice.statusEnum.labelEs.uppercase(Locale.ROOT),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = statusColor
                            )
                            Text(
                                text = formatMoney(invoice.amount),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = statusColor
                            )
                            Text(
                                text = invoice.concept,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Document Details
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            InitFundingDetailRow("Folio Factura", invoice.invoiceFolio)
                            if (invoice.receiptFolio.isNotBlank()) {
                                InitFundingDetailRow("Folio Recibido", invoice.receiptFolio)
                            }
                            InitFundingDetailRow("Fecha Operativa", invoice.fundingDateKey)
                            InitFundingDetailRow("Emitida", dateTimeFmt.format(Date(invoice.createdAt)))
                            InitFundingDetailRow("Gerente (Entrega)", invoice.managerName)
                            InitFundingDetailRow("Emitida por", invoice.createdByName)
                            InitFundingDetailRow("Medio de Entrega", invoice.deliveryMethod)
                            if (invoice.issuerNotes.isNotBlank()) {
                                InitFundingDetailRow("Nota de Emisión", invoice.issuerNotes)
                            }
                        }
                    }

                    // Validation & Caja Balance Impact
                    if (invoice.isValidatedConfirmed) {
                        Surface(
                            color = RiskGreen.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "CERTIFICACIÓN DE VALIDACIÓN Y RECIBIDO EN CAJA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskGreen
                                )
                                InitFundingDetailRow(
                                    "Fecha Recepción",
                                    invoice.validatedAt?.let { dateTimeFmt.format(Date(it)) } ?: "—"
                                )
                                InitFundingDetailRow("Validado y Recibido por", invoice.validatedByName)
                                InitFundingDetailRow("Saldo Anterior Caja", formatMoney(invoice.previousCajaBalance))
                                InitFundingDetailRow("Ingreso Caja Inicial", "+${formatMoney(invoice.amount)}")
                                InitFundingDetailRow("Nuevo Saldo Caja", formatMoney(invoice.newCajaBalance))
                                if (invoice.validationNote.isNotBlank()) {
                                    InitFundingDetailRow("Observación Recibido", invoice.validationNote)
                                }
                            }
                        }
                    } else if (invoice.isCancelled) {
                        Surface(
                            color = RiskRed.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "FACTURA ANULADA",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                InitFundingDetailRow("Anulada por", invoice.cancelledByName)
                                InitFundingDetailRow("Motivo", invoice.cancellationReason)
                            }
                        }
                    }

                    if (invoice.digitalSignatureHash.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Sello Digital de Integridad",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = invoice.digitalSignatureHash.take(32),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Physical Signature Block
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (mode == CajaInitialFundingReportMode.RECEIPT) {
                                    "CONSTANCIA DE RECIBIDO CONFORME EN CAJA"
                                } else {
                                    "FIRMAS DE AUTORIZACIÓN Y ENTREGA"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Spacer(Modifier.height(22.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Firma Gerencia", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = invoice.managerName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Spacer(Modifier.height(22.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Firma Depto. Caja", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = invoice.validatedByName.ifBlank { invoice.createdByName },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Print Bar
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cerrar")
                    }
                    Button(
                        onClick = {
                            if (mode == CajaInitialFundingReportMode.RECEIPT && invoice.isValidatedConfirmed) {
                                onPrintReceipt(invoice)
                            } else {
                                onPrintInvoice(invoice)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mode == CajaInitialFundingReportMode.RECEIPT) RiskGreen else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_init_report_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (mode == CajaInitialFundingReportMode.RECEIPT) "Imprimir Recibido" else "Imprimir Factura",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InitFundingDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
