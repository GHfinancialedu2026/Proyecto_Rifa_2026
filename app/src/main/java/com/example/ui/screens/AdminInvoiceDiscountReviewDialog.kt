package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CollectionInvoiceDiscountEntity
import com.example.data.local.CollectionInvoiceEntity
import com.example.data.repository.CollectionInvoiceEngine
import com.example.ui.components.formatMoney
import com.example.ui.theme.*

/**
 * Priority alert banner shown to the Administrator whenever one or more Sellers modified a
 * generated collection invoice by proposing discount(s) requiring Admin validation before payment.
 */
@Composable
fun AdminPendingDiscountReviewAlertBanner(
    pendingDiscountInvoices: List<CollectionInvoiceEntity>,
    onReviewDiscountInvoice: (CollectionInvoiceEntity) -> Unit,
    onViewInvoiceReport: (CollectionInvoiceEntity) -> Unit
) {
    if (pendingDiscountInvoices.isEmpty()) return
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val headerColor = if (isDark) Color(0xFFD97706) else Color(0xFFB45309)
    val onHeader = Color.White
    val bodyBg = if (isDark) Color(0xFF2B2112) else Color(0xFFFFFBEB)
    val accentText = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = bodyBg),
        border = BorderStroke(2.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_pending_discount_review_alert_banner")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(onHeader.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Alerta de descuento propuesto",
                        tint = onHeader,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (pendingDiscountInvoices.size == 1) {
                            "ALERTA: 1 Factura con Descuento por Validar"
                        } else {
                            "ALERTA: ${pendingDiscountInvoices.size} Facturas con Descuento por Validar"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeader,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "El vendedor modificó el monto original agregando un descuento. Acepta o elimina el cambio y reenvía la factura.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = onHeader.copy(alpha = 0.92f)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pendingDiscountInvoices.forEach { inv ->
                    val originalSettlement = CollectionInvoiceEngine.calculateSettlement(
                        totalSales = inv.totalSales,
                        totalPrizes = inv.totalPrizes,
                        sellerCommissionAmount = inv.sellerCommissionAmount,
                        adminNegativeCoverAmount = inv.adminNegativeCoverAmount,
                        sellerDiscountAmount = 0.0,
                        reclaimedPendingPrizesAmount = inv.reclaimedPendingPrizesAmount,
                        adminDiscountAmount = inv.adminDiscountAmount,
                        rotatorMovementDeductionAmount = inv.rotatorMovementDeductionAmount,
                        loanInstallmentDeductionAmount = inv.loanInstallmentDeductionAmount
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, headerColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_pending_discount_item_${inv.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${inv.boothName} (${inv.boothCode})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${inv.invoiceFolio} • ${inv.sellerName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    color = headerColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "-${formatMoney(inv.sellerDiscountAmount)}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = accentText,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Original: ${formatMoney(originalSettlement.finalPayableAmount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Propuesto: ${formatMoney(inv.finalPayableAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentText
                                )
                            }
                            if (inv.sellerDiscountDetail.isNotBlank()) {
                                Text(
                                    text = "Detalle: ${inv.sellerDiscountDetail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onViewInvoiceReport(inv) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_discount_alert_report_btn_${inv.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = "Ver reporte",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reporte")
                                }
                                Button(
                                    onClick = { onReviewDiscountInvoice(inv) },
                                    colors = ButtonDefaults.buttonColors(containerColor = headerColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_review_discount_btn_${inv.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Revisar Descuento",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog allowing the Administrator to accept or permanently delete each Seller-proposed discount
 * on an invoice, preview the recalculated net total, and resend the updated invoice to the Seller.
 */
@Composable
fun AdminReviewSellerDiscountDialog(
    invoice: CollectionInvoiceEntity,
    invoiceDiscounts: List<CollectionInvoiceDiscountEntity>,
    onResendValidatedInvoice: (acceptedDiscountIds: Set<String>, adminNote: String) -> Unit,
    onDismiss: () -> Unit
) {
    val pendingSellerDiscounts = remember(invoice.id, invoiceDiscounts) {
        invoiceDiscounts.filter {
            it.invoiceId == invoice.id &&
                it.detailedByRoleEnum.isStandardSeller &&
                it.evaluationNote.contains(CollectionInvoiceEntity.SELLER_DISCOUNT_PENDING_ADMIN_MARKER)
        }
    }
    val alreadyApprovedSellerDiscounts = remember(invoice.id, invoiceDiscounts) {
        invoiceDiscounts.filter {
            it.invoiceId == invoice.id &&
                it.detailedByRoleEnum.isStandardSeller &&
                !it.evaluationNote.contains(CollectionInvoiceEntity.SELLER_DISCOUNT_PENDING_ADMIN_MARKER)
        }
    }
    val alreadyApprovedTotal = remember(alreadyApprovedSellerDiscounts) {
        alreadyApprovedSellerDiscounts.sumOf { it.amount }
    }

    var acceptedIds by remember(invoice.id, pendingSellerDiscounts) {
        mutableStateOf(pendingSellerDiscounts.map { it.id }.toSet())
    }
    var adminNote by remember(invoice.id) { mutableStateOf("") }

    val acceptedNewTotal = remember(pendingSellerDiscounts, acceptedIds) {
        pendingSellerDiscounts.filter { it.id in acceptedIds }.sumOf { it.amount }
    }
    val deletedNewTotal = remember(pendingSellerDiscounts, acceptedIds) {
        pendingSellerDiscounts.filter { it.id !in acceptedIds }.sumOf { it.amount }
    }
    val totalSellerDiscountAfterDecision = alreadyApprovedTotal + acceptedNewTotal

    val baseBeforeSellerDiscounts = remember(invoice) {
        CollectionInvoiceEngine.calculateSettlement(
            totalSales = invoice.totalSales,
            totalPrizes = invoice.totalPrizes,
            sellerCommissionAmount = invoice.sellerCommissionAmount,
            adminNegativeCoverAmount = invoice.adminNegativeCoverAmount,
            sellerDiscountAmount = 0.0,
            reclaimedPendingPrizesAmount = invoice.reclaimedPendingPrizesAmount,
            adminDiscountAmount = invoice.adminDiscountAmount,
            rotatorMovementDeductionAmount = invoice.rotatorMovementDeductionAmount,
            loanInstallmentDeductionAmount = invoice.loanInstallmentDeductionAmount
        ).finalPayableAmount
    }
    val updatedSettlement = remember(invoice, totalSellerDiscountAfterDecision) {
        CollectionInvoiceEngine.calculateSettlement(
            totalSales = invoice.totalSales,
            totalPrizes = invoice.totalPrizes,
            sellerCommissionAmount = invoice.sellerCommissionAmount,
            adminNegativeCoverAmount = invoice.adminNegativeCoverAmount,
            sellerDiscountAmount = totalSellerDiscountAfterDecision,
            reclaimedPendingPrizesAmount = invoice.reclaimedPendingPrizesAmount,
            adminDiscountAmount = invoice.adminDiscountAmount,
            rotatorMovementDeductionAmount = invoice.rotatorMovementDeductionAmount,
            loanInstallmentDeductionAmount = invoice.loanInstallmentDeductionAmount
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_review_seller_discount_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = RiskAmber)
                    Text(
                        text = "Validar Descuento del Vendedor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "${invoice.invoiceFolio} • ${invoice.boothName} (${invoice.sellerName})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Decide para cada descuento si lo aceptas o lo eliminas antes de reenviar la factura al vendedor para su pago:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (alreadyApprovedTotal > 0.005) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Descuentos ya aceptados previamente:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "-${formatMoney(alreadyApprovedTotal)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = RiskGreen
                            )
                        }
                    }
                }

                if (pendingSellerDiscounts.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { acceptedIds = pendingSellerDiscounts.map { it.id }.toSet() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_discount_accept_all_btn")
                        ) {
                            Text("Aceptar Todos", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { acceptedIds = emptySet() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_discount_delete_all_btn")
                        ) {
                            Text("Eliminar Todos", color = RiskRed, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (pendingSellerDiscounts.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No se encontraron líneas individuales pendientes. Al reenviar se actualizará la factura con los descuentos vigentes.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    pendingSellerDiscounts.forEach { disc ->
                        val isAccepted = disc.id in acceptedIds
                        val cardColor = if (isAccepted) {
                            RiskGreenContainer.copy(alpha = 0.45f)
                        } else {
                            RiskRedContainer.copy(alpha = 0.45f)
                        }
                        val borderColor = if (isAccepted) RiskGreen else RiskRed

                        Surface(
                            color = cardColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.3.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_review_discount_row_${disc.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = disc.discountTypeLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = disc.detail.ifBlank { "Sin detalle adicional" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "-${formatMoney(disc.amount)}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = borderColor
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = isAccepted,
                                        onClick = { acceptedIds = acceptedIds + disc.id },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = if (isAccepted) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("Aceptar", fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_accept_discount_chip_${disc.id}")
                                    )
                                    FilterChip(
                                        selected = !isAccepted,
                                        onClick = { acceptedIds = acceptedIds - disc.id },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.DeleteForever,
                                                contentDescription = null,
                                                tint = if (!isAccepted) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("Eliminar", fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_delete_discount_chip_${disc.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = adminNote,
                    onValueChange = { adminNote = it },
                    label = { Text("Nota para el vendedor (opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_discount_review_note_input")
                )

                // Live summary of final invoice payable amount after Admin decision
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, ImperialTeal),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        InvoiceKeyValueRow(
                            label = "Monto original factura:",
                            value = formatMoney(baseBeforeSellerDiscounts),
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                        InvoiceKeyValueRow(
                            label = "Descuento aceptado:",
                            value = "-${formatMoney(totalSellerDiscountAfterDecision)}",
                            valueColor = if (totalSellerDiscountAfterDecision > 0.005) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (deletedNewTotal > 0.005) {
                            InvoiceKeyValueRow(
                                label = "Descuento eliminado:",
                                value = formatMoney(deletedNewTotal),
                                valueColor = RiskRed
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                        InvoiceKeyValueRow(
                            label = "Nuevo total a pagar:",
                            value = formatMoney(updatedSettlement.finalPayableAmount),
                            valueColor = ImperialTeal,
                            bold = true
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onResendValidatedInvoice(acceptedIds, adminNote.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_resend_validated_invoice_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reenviar Factura al Vendedor", fontWeight = FontWeight.ExtraBold)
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
