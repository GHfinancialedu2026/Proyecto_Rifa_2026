package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.AdminTreasuryRequirementBreakdown
import com.example.data.repository.CollectionInvoiceEngine
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Popup modal dialog displaying the complete historical ledger of invoices already delivered
 * to the Caja department (`CollectionInvoiceStatus.DELIVERED_TO_TREASURY`) for an Administrator.
 */
@Composable
fun AdminDeliveredToCajaHistoryDialog(
    actor: UserEntity,
    deliveredInvoices: List<CollectionInvoiceEntity>,
    timeZone: TimeZone,
    onViewInvoiceReport: (CollectionInvoiceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val isCommissionAdmin = actor.compEnum == CompensationType.PERCENTAGE
    val sortedDelivered = remember(deliveredInvoices) {
        deliveredInvoices.sortedByDescending { it.deliveredToTreasuryAt ?: it.createdAt }
    }
    val deliveredBreakdown: AdminTreasuryRequirementBreakdown = remember(actor, sortedDelivered) {
        CollectionInvoiceEngine.computeAdminTreasuryRequirement(
            admin = actor,
            invoices = sortedDelivered
        )
    }
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val totalDeliveredDraws = remember(sortedDelivered) {
        sortedDelivered.sumOf { it.pendingDrawsCount }
    }
    val totalDeliveredDisplayAmount = if (isCommissionAdmin) {
        deliveredBreakdown.commissionAdminCajaFormulaAmount
    } else {
        deliveredBreakdown.standardCashNetAmount.coerceAtLeast(0.0)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.8.dp, ImperialTeal),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .fillMaxHeight(0.88f)
                .testTag("admin_delivered_history_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(MidnightNavy, ImperialTeal)))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Histórico ya entregadas a Caja",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Histórico: Ya Entregadas a Caja",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${sortedDelivered.size} factura(s) entregada(s) • $totalDeliveredDraws sorteo(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_delivered_history_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar histórico",
                            tint = Color.White
                        )
                    }
                }

                // Body
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Dual summary boxes matching Entradas/Salidas style
                    item(key = "delivered_history_summary_boxes") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = RiskGreenContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, RiskGreen),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Facturas Entregadas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${sortedDelivered.size}",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Black
                                        ),
                                        color = RiskGreen
                                    )
                                    Text(
                                        text = "$totalDeliveredDraws sorteo(s) liquidado(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                color = ImperialTeal.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, ImperialTeal),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Entregado a Caja",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = formatMoney(totalDeliveredDisplayAmount),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 16.sp
                                        ),
                                        color = ImperialTeal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Venta: ${formatMoney(deliveredBreakdown.totalSales)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (isCommissionAdmin && sortedDelivered.isNotEmpty()) {
                        item(key = "delivered_history_commission_summary") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Resumen Histórico Acumulado (Admin Comisión)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    InvoiceKeyValueRow(
                                        label = "Venta total entregada:",
                                        value = formatMoney(deliveredBreakdown.totalSales),
                                        valueColor = MidnightNavy,
                                        bold = true
                                    )
                                    InvoiceKeyValueRow(
                                        label = "Premios en facturas entregadas:",
                                        value = "-${formatMoney(deliveredBreakdown.totalPrizes)}",
                                        valueColor = RiskRed
                                    )
                                    InvoiceKeyValueRow(
                                        label = "Com. vendedores por comisión:",
                                        value = "-${formatMoney(deliveredBreakdown.commissionSellersTotal)}",
                                        valueColor = BurnishedGold
                                    )
                                    InvoiceKeyValueRow(
                                        label = "Pago Admin (${"%.1f".format(deliveredBreakdown.adminCommissionPct)}%) + Gastos Op. (${"%.1f".format(deliveredBreakdown.adminOperationalExpensePct)}%):",
                                        value = formatMoney(deliveredBreakdown.totalAdminSalesCommission),
                                        valueColor = RiskGreen,
                                        bold = true
                                    )
                                    if (deliveredBreakdown.fixedSalarySellerDiscountsTotal > 0.0) {
                                        InvoiceKeyValueRow(
                                            label = "Desc. vendedores pago fijo:",
                                            value = "-${formatMoney(deliveredBreakdown.fixedSalarySellerDiscountsTotal)}",
                                            valueColor = RiskRed
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    InvoiceKeyValueRow(
                                        label = "Efectivo neto recaudado en facturas:",
                                        value = formatMoney(deliveredBreakdown.standardCashNetAmount),
                                        valueColor = ImperialTeal,
                                        bold = true
                                    )
                                }
                            }
                        }
                    }

                    if (sortedDelivered.isEmpty()) {
                        item(key = "delivered_history_empty") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Inventory2,
                                        contentDescription = "Sin facturas entregadas",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "Aún no tienes facturas entregadas a Caja",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Cuando entregues facturas cobradas al departamento de Caja, aparecerán aquí en tu histórico con su fecha y respaldo.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(sortedDelivered, key = { it.id }) { invoice ->
                            DeliveredHistoryInvoiceCard(
                                invoice = invoice,
                                deliveredFormattedDate = fmt.format(Date(invoice.deliveredToTreasuryAt ?: invoice.createdAt)),
                                onViewReport = { onViewInvoiceReport(invoice) }
                            )
                        }
                    }
                }

                // Footer
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_delivered_history_close_btn")
                    ) {
                        Text("Cerrar Histórico", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeliveredHistoryInvoiceCard(
    invoice: CollectionInvoiceEntity,
    deliveredFormattedDate: String,
    onViewReport: () -> Unit
) {
    val isInflow = invoice.adminCashInflowAmount >= invoice.adminCashOutflowAmount
    val netAmount = invoice.adminCashInflowAmount - invoice.adminCashOutflowAmount

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, RiskGreen.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("delivered_history_invoice_${invoice.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Entregada a Caja",
                        tint = RiskGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = invoice.invoiceFolio,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MidnightNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = RiskGreenContainer.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, RiskGreen)
                ) {
                    Text(
                        text = "Entregada a Caja",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RiskGreen,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = "${invoice.boothName} (${invoice.boothCode}) • Vend: ${invoice.sellerName}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "Entregada: $deliveredFormattedDate • ${invoice.pendingDrawsCount} sorteo(s) • ${invoice.sellerCompEnum.labelEs}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    InvoiceKeyValueRow(
                        label = "Ventas / Premios:",
                        value = "${formatMoney(invoice.totalSales)} / -${formatMoney(invoice.totalPrizes)}",
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                    if (invoice.sellerCommissionAmount > 0.0) {
                        InvoiceKeyValueRow(
                            label = "Comisión vendedor (${"%.1f".format(invoice.sellerCommissionPct)}%):",
                            value = "-${formatMoney(invoice.sellerCommissionAmount)}",
                            valueColor = BurnishedGold
                        )
                    }
                    if (invoice.totalDiscountsAmount > 0.0) {
                        InvoiceKeyValueRow(
                            label = "Descuentos aplicados:",
                            value = "-${formatMoney(invoice.totalDiscountsAmount)}",
                            valueColor = RiskRed
                        )
                    }
                    InvoiceKeyValueRow(
                        label = if (isInflow) "Entrada neta factura:" else "Salida neta factura:",
                        value = if (netAmount >= 0.0) "+${formatMoney(netAmount)}" else "-${formatMoney(kotlin.math.abs(netAmount))}",
                        valueColor = if (isInflow) RiskGreen else RiskRed,
                        bold = true
                    )
                }
            }

            OutlinedButton(
                onClick = onViewReport,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("delivered_history_view_report_${invoice.id}")
            ) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ver Reporte / Imprimir", fontWeight = FontWeight.Bold)
            }
        }
    }
}
