package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Priority notification banner shown to the Administrator when:
 * 1) A Seller has confirmed receipt of an independent prize return invoice (unacknowledged), OR
 * 2) There are independent return invoices currently awaiting Seller confirmation.
 */
@Composable
fun AdminReclaimedPrizeReturnNotificationBanner(
    unacknowledgedConfirmed: List<ReclaimedPrizeReturnInvoiceEntity>,
    pendingSellerConfirm: List<ReclaimedPrizeReturnInvoiceEntity>,
    onViewInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    onAcknowledgeConfirmed: (ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    onOpenReturnInvoicesSubtab: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (unacknowledgedConfirmed.isEmpty() && pendingSellerConfirm.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        unacknowledgedConfirmed.take(2).forEach { inv ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RiskGreenContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.5.dp, RiskGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_prize_return_confirmed_notice_${inv.id}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MarkEmailRead,
                            contentDescription = "Devolución confirmada por vendedor",
                            tint = RiskGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Devolución Confirmada por Vendedor (${inv.returnInvoiceFolio})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${inv.sellerConfirmedByName.ifBlank { inv.sellerName }} confirmó recibir ${formatMoney(inv.prizeAmount)} • Boleto ${inv.shortFolio} (#${inv.winningNumber}) • ${inv.boothName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onViewInvoice(inv) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_prize_return_notice_view_${inv.id}")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Ver Factura", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onAcknowledgeConfirmed(inv) },
                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_prize_return_notice_ack_${inv.id}")
                        ) {
                            Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Entendido", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

        if (pendingSellerConfirm.isNotEmpty()) {
            val totalPending = pendingSellerConfirm.sumOf { it.prizeAmount }
            Surface(
                onClick = onOpenReturnInvoicesSubtab,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_prize_return_pending_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Facturas de devolución pendientes de confirmación",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${pendingSellerConfirm.size} factura(s) de devolución esperando confirmación del vendedor",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Monto en tránsito de devolución: ${formatMoney(totalPending)} • Toca para gestionar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Ver facturas de devolución",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * Dialog allowing the Administrator to generate an independent Return Invoice (`DEV-PRM-...`)
 * for a reclaimed prize that has NOT been delivered to Caja (or was authorized back by Management/Owner).
 */
@Composable
fun CreateReclaimedPrizeReturnInvoiceDialog(
    prize: ReclaimedPendingPrizeEntity,
    onConfirmCreate: (reasonNote: String) -> Unit,
    onInspectTicket: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var reasonNote by remember(prize.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("create_prize_return_invoice_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.ReceiptLong,
                contentDescription = "Generar factura de devolución de premio",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Generar Factura de Devolución de Premio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Boleto / Número:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${prize.shortFolio} • #${prize.winningNumber}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Sorteo:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${prize.drawName} (${prize.drawDateDisplay})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Puesto / Vendedor:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${prize.boothName} • ${prize.sellerName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Código de Factura:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = prize.sourceInvoiceFolio,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Monto a Devolver:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = formatMoney(prize.prizeAmount),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                    }
                }

                if (onInspectTicket != null) {
                    OutlinedButton(
                        onClick = onInspectTicket,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("create_return_inspect_ticket_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ConfirmationNumber,
                            contentDescription = "Ver detalle completo del boleto",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Ver Detalle Completo del Boleto", fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "Se emitirá una factura independiente con folio de devolución y se enviará una notificación prioritaria al vendedor (${prize.sellerName}) para que confirme la recepción del dinero.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = reasonNote,
                    onValueChange = { reasonNote = it },
                    label = { Text("Motivo o detalle de devolución (opcional)") },
                    placeholder = { Text("Ej.: Cliente presentó boleto ganador para pago en puesto") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_prize_return_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCreate(reasonNote) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_create_prize_return_invoice_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Emitir Factura", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_create_prize_return_invoice_btn")
            ) {
                Text("Cancelar", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * Dialog displaying full details of an independent Reclaimed Prize Return Invoice (`DEV-PRM-...`)
 * with Print action and contextual Seller Confirm or Admin Cancel buttons.
 */
@Composable
fun ReclaimedPrizeReturnInvoiceDetailDialog(
    invoice: ReclaimedPrizeReturnInvoiceEntity,
    timeZone: TimeZone,
    canSellerConfirm: Boolean = false,
    canAdminCancel: Boolean = false,
    onPrintInvoice: (Context, ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    onSellerConfirm: (() -> Unit)? = null,
    onAdminCancel: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }
    }
    val statusColor = when (invoice.statusEnum) {
        ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM -> RiskAmber
        ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER -> RiskGreen
        ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN -> RiskRed
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("prize_return_invoice_detail_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Factura de Devolución de Premio",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = invoice.returnInvoiceFolio,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, statusColor)
                    ) {
                        Text(
                            text = invoice.statusEnum.shortLabelEs.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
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
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ReturnInvoiceDetailRow("Estado:", invoice.statusEnum.labelEs, statusColor)
                        ReturnInvoiceDetailRow("Fecha Emisión:", fmt.format(Date(invoice.createdAt)))
                        ReturnInvoiceDetailRow("Factura Origen:", invoice.sourceCollectionInvoiceFolio, mono = true)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ReturnInvoiceDetailRow("Puesto:", "${invoice.boothName}${if (invoice.boothCode.isNotBlank()) " (${invoice.boothCode})" else ""}")
                        ReturnInvoiceDetailRow("Vendedor:", invoice.sellerName)
                        ReturnInvoiceDetailRow("Administrador:", invoice.adminName)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ReturnInvoiceDetailRow("Boleto / Número:", "${invoice.shortFolio} • #${invoice.winningNumber}", mono = true)
                        ReturnInvoiceDetailRow("Sorteo:", "${invoice.drawName} (${invoice.drawDateDisplay})")
                        ReturnInvoiceDetailRow(
                            "Monto Devuelto:",
                            formatMoney(invoice.prizeAmount),
                            RiskGreen,
                            mono = true
                        )
                    }
                }

                if (invoice.reasonNote.isNotBlank()) {
                    Text(
                        text = "Motivo / Detalle: ${invoice.reasonNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (invoice.isConfirmedBySeller && invoice.sellerConfirmedAt != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RiskGreenContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, RiskGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Confirmado por ${invoice.sellerConfirmedByName.ifBlank { invoice.sellerName }}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                            Text(
                                text = "Fecha confirmación: ${fmt.format(Date(invoice.sellerConfirmedAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (invoice.sellerConfirmationNote.isNotBlank()) {
                                Text(
                                    text = "Nota vendedor: ${invoice.sellerConfirmationNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else if (invoice.isCancelled && invoice.cancelledAt != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RiskRedContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, RiskRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Anulada por ${invoice.cancelledByName} (${fmt.format(Date(invoice.cancelledAt))})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                            if (invoice.cancellationReason.isNotBlank()) {
                                Text(
                                    text = "Motivo: ${invoice.cancellationReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { onPrintInvoice(context, invoice) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("print_prize_return_invoice_btn")
                ) {
                    Icon(Icons.Default.Print, contentDescription = "Imprimir factura de devolución", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Imprimir Factura de Devolución", fontWeight = FontWeight.Bold)
                }

                if (canAdminCancel && invoice.isPendingSellerConfirm && onAdminCancel != null) {
                    OutlinedButton(
                        onClick = onAdminCancel,
                        border = BorderStroke(1.dp, RiskRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("cancel_pending_prize_return_invoice_btn")
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Anular Factura Pendiente", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            if (canSellerConfirm && invoice.isPendingSellerConfirm && onSellerConfirm != null) {
                Button(
                    onClick = onSellerConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dialog_seller_confirm_prize_return_btn")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Confirmar Recepción", fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("close_prize_return_invoice_detail_btn")
                ) {
                    Text("Cerrar", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = if (canSellerConfirm && invoice.isPendingSellerConfirm && onSellerConfirm != null) {
            {
                TextButton(onClick = onDismiss) {
                    Text("Cerrar")
                }
            }
        } else null
    )
}

@Composable
private fun ReturnInvoiceDetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = if (mono) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dialog for Admin to cancel an unconfirmed return invoice with a brief reason.
 */
@Composable
fun CancelReclaimedPrizeReturnInvoiceDialog(
    invoice: ReclaimedPrizeReturnInvoiceEntity,
    onConfirmCancel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember(invoice.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Anular Factura de Devolución",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = RiskRed
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Al anular ${invoice.returnInvoiceFolio} (${formatMoney(invoice.prizeAmount)} • Boleto ${invoice.shortFolio}), el premio volverá a su custodia anterior antes de la devolución.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo de anulación") },
                    placeholder = { Text("Ej.: Emitida por error de puesto o boleto") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_prize_return_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCancel(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_cancel_prize_return_btn")
            ) {
                Text("Sí, Anular", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Volver")
            }
        }
    )
}

/**
 * LazyListScope section rendering all Independent Return Invoices (`DEV-PRM-...`) for Admin/Management/Owner.
 */
fun LazyListScope.reclaimedPrizeReturnInvoicesListItems(
    returnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>,
    canAdminCancel: Boolean,
    timeZone: TimeZone,
    onViewInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    onRequestCancelInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit
) {
    val pendingCount = returnInvoices.count { it.isPendingSellerConfirm }
    val confirmedCount = returnInvoices.count { it.isConfirmedBySeller }
    item(key = "return_invoices_list_header") {
        SectionHeader(
            title = "Facturas Independientes de Devolución (${returnInvoices.size})",
            subtitle = "$pendingCount esperando confirmación del vendedor • $confirmedCount confirmadas y devueltas"
        )
    }

    if (returnInvoices.isEmpty()) {
        item(key = "return_invoices_list_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "No hay facturas de devolución de premios en el período seleccionado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(returnInvoices, key = { "ret_inv_card_${it.id}" }) { inv ->
            ReturnInvoiceCard(
                invoice = inv,
                timeZone = timeZone,
                canAdminCancel = canAdminCancel,
                onView = { onViewInvoice(inv) },
                onCancel = { onRequestCancelInvoice(inv) }
            )
        }
    }
}

@Composable
private fun ReturnInvoiceCard(
    invoice: ReclaimedPrizeReturnInvoiceEntity,
    timeZone: TimeZone,
    canAdminCancel: Boolean,
    onView: () -> Unit,
    onCancel: () -> Unit
) {
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply { this.timeZone = timeZone }
    }
    val accent = when (invoice.statusEnum) {
        ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM -> RiskAmber
        ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER -> RiskGreen
        ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN -> RiskRed
    }
    val onHeader = panelHeaderContentColor(accent)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, accent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("return_invoice_card_${invoice.returnInvoiceFolio}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${invoice.returnInvoiceFolio} • ${invoice.statusEnum.shortLabelEs.uppercase()}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = onHeader,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatMoney(invoice.prizeAmount),
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = onHeader
                )
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Boleto ${invoice.shortFolio} (#${invoice.winningNumber}) • ${invoice.drawName} (${invoice.drawDateDisplay})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Puesto: ${invoice.boothName} • Vendedor: ${invoice.sellerName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Origen: ${invoice.sourceCollectionInvoiceFolio} • Emitida: ${fmt.format(Date(invoice.createdAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (invoice.reasonNote.isNotBlank()) {
                    Text(
                        text = "Detalle: ${invoice.reasonNote}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (invoice.isConfirmedBySeller && invoice.sellerConfirmedAt != null) {
                    Text(
                        text = "Confirmada por ${invoice.sellerConfirmedByName.ifBlank { invoice.sellerName }} el ${fmt.format(Date(invoice.sellerConfirmedAt))}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RiskGreen
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onView,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("view_return_invoice_btn_${invoice.id}")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Ver / Imprimir", fontWeight = FontWeight.Bold)
                    }
                    if (canAdminCancel && invoice.isPendingSellerConfirm) {
                        OutlinedButton(
                            onClick = onCancel,
                            border = BorderStroke(1.dp, RiskRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cancel_return_invoice_btn_${invoice.id}")
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Anular", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full "Reporte de Facturas de Movimiento: Premios Requeridos – Devolución" section
 * inside the Recaudaciones -> Premios Requeridos submenu.
 */
fun LazyListScope.reclaimedPrizeMovementReportItems(
    snapshot: ReclaimedPrizeMovementReportSnapshot,
    periodLabel: String,
    selectedFilter: ReclaimedMovementReportFilter,
    onSelectFilter: (ReclaimedMovementReportFilter) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    canAdminCancel: Boolean,
    timeZone: TimeZone,
    onPrintReport: (Context) -> Unit,
    onViewReturnInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    onCancelReturnInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit
) {
    item(key = "reclaimed_movement_report_header") {
        SectionHeader(
            title = "Reporte de Facturas de Movimiento: Premios Requeridos – Devolución",
            subtitle = "Período: $periodLabel • Trazabilidad completa de requerimientos y devoluciones"
        )
    }

    item(key = "reclaimed_movement_report_summary_card") {
        val context = LocalContext.current
        val s = snapshot.summary
        val headerColor = MaterialTheme.colorScheme.primary
        val onHeader = panelHeaderContentColor(headerColor)

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.8.dp, headerColor),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reclaimed_movement_report_summary_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerColor)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assessment,
                            contentDescription = "Resumen reporte de movimientos",
                            tint = onHeader,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Resumen de Movimientos (${snapshot.allRows.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = onHeader
                        )
                    }
                }
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MovementReportMetricBox(
                            title = "Requeridos",
                            amount = formatMoney(s.totalReclaimedAmount),
                            countText = "${s.totalReclaimedCount} premio(s)",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MovementReportMetricBox(
                            title = "En Manos Admin",
                            amount = formatMoney(s.heldByAdminAmount),
                            countText = "${s.heldByAdminCount} devolvible(s)",
                            accent = RiskAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MovementReportMetricBox(
                            title = "Entregados a Caja",
                            amount = formatMoney(s.deliveredToCajaAmount),
                            countText = "${s.deliveredToCajaCount} en Caja",
                            accent = ImperialTeal,
                            modifier = Modifier.weight(1f)
                        )
                        MovementReportMetricBox(
                            title = "Dev. Por Confirmar",
                            amount = formatMoney(s.pendingReturnInvoicesAmount),
                            countText = "${s.pendingReturnInvoicesCount} factura(s)",
                            accent = InfoBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MovementReportMetricBox(
                            title = "Dev. Confirmadas",
                            amount = formatMoney(s.confirmedReturnInvoicesAmount),
                            countText = "${s.confirmedReturnInvoicesCount} devuelto(s)",
                            accent = RiskGreen,
                            modifier = Modifier.weight(1f)
                        )
                        MovementReportMetricBox(
                            title = "Dev. Anuladas",
                            amount = formatMoney(s.cancelledReturnInvoicesAmount),
                            countText = "${s.cancelledReturnInvoicesCount} anulada(s)",
                            accent = RiskRed,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        onClick = { onPrintReport(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("print_reclaimed_movement_report_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Imprimir reporte de movimientos", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Imprimir Reporte de Movimientos", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    item(key = "reclaimed_movement_report_filters") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("Buscar folio, boleto, puesto, vendedor o sorteo") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar movimiento") },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reclaimed_movement_search_input")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ReclaimedMovementReportFilter.entries, key = { it.name }) { f ->
                    FilterChip(
                        selected = selectedFilter == f,
                        onClick = { onSelectFilter(f) },
                        label = { Text(f.labelEs, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.testTag("reclaimed_movement_filter_${f.name.lowercase()}")
                    )
                }
            }
        }
    }

    if (snapshot.filteredRows.isEmpty()) {
        item(key = "reclaimed_movement_report_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.FolderOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "No se encontraron facturas de movimiento de premios en este filtro.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(snapshot.filteredRows, key = { "mov_row_${it.id}" }) { row ->
            MovementReportRowCard(
                row = row,
                timeZone = timeZone,
                canAdminCancel = canAdminCancel,
                onViewReturnInvoice = onViewReturnInvoice,
                onCancelReturnInvoice = onCancelReturnInvoice
            )
        }
    }
}

@Composable
private fun MovementReportMetricBox(
    title: String,
    amount: String,
    countText: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MovementReportRowCard(
    row: ReclaimedPrizeMovementRow,
    timeZone: TimeZone,
    canAdminCancel: Boolean,
    onViewReturnInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    onCancelReturnInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit
) {
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply { this.timeZone = timeZone }
    }
    val accent = when (row.type) {
        ReclaimedPrizeMovementType.REQUERIMIENTO -> MaterialTheme.colorScheme.primary
        ReclaimedPrizeMovementType.DEVOLUCION_PENDIENTE -> RiskAmber
        ReclaimedPrizeMovementType.DEVOLUCION_CONFIRMADA -> RiskGreen
        ReclaimedPrizeMovementType.DEVOLUCION_ANULADA -> RiskRed
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("movement_report_row_${row.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, accent)
                    ) {
                        Text(
                            text = row.type.badgeEs,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = row.documentFolio,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatMoney(row.amount),
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
            }
            Text(
                text = "Boleto ${row.shortFolio} (#${row.winningNumber}) • ${row.drawName} (${row.drawDateDisplay})",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Puesto: ${row.boothName} • Vendedor: ${row.sellerName} • Admin: ${row.adminName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Fecha: ${fmt.format(Date(row.timestampMillis))}${if (row.type != ReclaimedPrizeMovementType.REQUERIMIENTO && row.linkedOriginFolio.isNotBlank()) " • Fact. Origen: ${row.linkedOriginFolio}" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = row.detailNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            row.returnInvoice?.let { retInv ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onViewReturnInvoice(retInv) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("movement_view_return_invoice_${retInv.id}")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Ver / Imprimir", fontWeight = FontWeight.Bold)
                    }
                    if (canAdminCancel && retInv.isPendingSellerConfirm) {
                        OutlinedButton(
                            onClick = { onCancelReturnInvoice(retInv) },
                            border = BorderStroke(1.dp, RiskRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("movement_cancel_return_invoice_${retInv.id}")
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Anular", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Seller-side priority notification banner shown on POS screens when an Administrator has issued
 * an independent prize return invoice waiting for the Seller's receipt confirmation.
 */
@Composable
fun SellerPendingPrizeReturnBanner(
    pendingReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>,
    onGoToCajaToConfirm: () -> Unit,
    onInspectFirstInvoice: (ReclaimedPrizeReturnInvoiceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val first = pendingReturnInvoices.firstOrNull() ?: return
    val totalAmt = pendingReturnInvoices.sumOf { it.prizeAmount }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = RiskGreenContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.6.dp, RiskGreen),
        modifier = modifier
            .fillMaxWidth()
            .testTag("seller_pending_prize_return_pos_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = "Devolución de premio por confirmar",
                    tint = RiskGreen,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (pendingReturnInvoices.size == 1) {
                            "Devolución de Premio por Confirmar (${first.returnInvoiceFolio})"
                        } else {
                            "${pendingReturnInvoices.size} Devoluciones de Premios por Confirmar"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Admin ${first.adminName} emitió factura de devolución por ${formatMoney(totalAmt)} (Boleto ${first.shortFolio} #${first.winningNumber}). Confirma la recepción para habilitar el pago.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onInspectFirstInvoice(first) },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("seller_pos_banner_confirm_prize_return_btn")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Revisar y Confirmar", fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = onGoToCajaToConfirm,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("seller_pos_banner_open_caja_btn")
                ) {
                    Text("Ir a Caja", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Seller-side confirmation dialog for acknowledging receipt of an independent prize return invoice.
 */
@Composable
fun SellerConfirmPrizeReturnDialog(
    invoice: ReclaimedPrizeReturnInvoiceEntity,
    onConfirmReceipt: (confirmationNote: String) -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember(invoice.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("seller_confirm_prize_return_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Confirmar recepción de devolución de premio",
                tint = RiskGreen,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Confirmar Recepción de Premio Devuelto",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RiskGreenContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, RiskGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReturnInvoiceDetailRow("Factura Devolución:", invoice.returnInvoiceFolio, mono = true)
                        ReturnInvoiceDetailRow("Boleto / Número:", "${invoice.shortFolio} • #${invoice.winningNumber}", mono = true)
                        ReturnInvoiceDetailRow("Sorteo:", "${invoice.drawName} (${invoice.drawDateDisplay})")
                        ReturnInvoiceDetailRow("Emitida por:", invoice.adminName)
                        ReturnInvoiceDetailRow("Monto Recibido:", formatMoney(invoice.prizeAmount), RiskGreen, mono = true)
                    }
                }
                Text(
                    text = "Al confirmar, declaras haber recibido el efectivo de este premio devuelto por tu Administrador. El boleto quedará habilitado para pago y se notificará la confirmación al Administrador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Observación de recepción (opcional)") },
                    placeholder = { Text("Ej.: Efectivo recibido completo en puesto") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_confirm_prize_return_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReceipt(note) },
                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("seller_confirm_prize_return_submit_btn")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirmar Recibido", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar", fontWeight = FontWeight.Bold)
            }
        }
    )
}
