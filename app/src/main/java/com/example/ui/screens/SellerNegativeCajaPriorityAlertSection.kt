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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BoothEntity
import com.example.data.local.CollectionInvoiceEntity
import com.example.data.local.CompensationType
import com.example.data.local.FraudAnomalyAlertEntity
import com.example.data.local.UserEntity
import com.example.data.repository.BoothCollectionOverview
import com.example.ui.components.formatMoney
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * #1 Priority Solid Red Top Bar rendered globally for Administrators (and Executives)
 * whenever one or more Sellers enter a negative Caja balance after a winning number is declared.
 * Once the payout invoice sending money to the Seller has been generated, allows the Administrator
 * to close the red alert directly.
 */
@Composable
fun GlobalAdminNegativeCajaPriorityBar(
    alerts: List<FraudAnomalyAlertEntity>,
    boothsById: Map<String, BoothEntity>,
    usersById: Map<String, UserEntity>,
    coveringInvoicesByAlertId: Map<String, CollectionInvoiceEntity> = emptyMap(),
    canForceClose: Boolean = false,
    onCloseAlert: ((FraudAnomalyAlertEntity) -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (alerts.isEmpty()) return
    val first = alerts.first()
    val firstBooth = boothsById[first.boothId]
    val firstSeller = usersById[first.sellerId]
    val firstCoveringInvoice = coveringInvoicesByAlertId[first.id]
    val coveredCount = alerts.count { it.id in coveringInvoicesByAlertId }
    val allClosable = onCloseAlert != null && alerts.all { it.id in coveringInvoicesByAlertId || canForceClose }

    val summaryText = if (alerts.size == 1) {
        val sellerName = firstSeller?.fullName?.ifBlank { "Vendedor" } ?: "Vendedor"
        val boothName = firstBooth?.name?.ifBlank { "Puesto" } ?: "Puesto"
        if (firstCoveringInvoice != null) {
            "FACTURA ${firstCoveringInvoice.invoiceFolio} GENERADA • Saldo negativo de $sellerName ($boothName) cubierto para pago. Puede cerrar esta alerta."
        } else {
            "PRIORIDAD • SALDO NEGATIVO EN CAJA: $sellerName ($boothName) requiere dinero para pagar premios y ganancia %. Toque para ver detalle."
        }
    } else {
        if (coveredCount == alerts.size) {
            "FACTURAS GENERADAS (${alerts.size}) • Aporte enviado a los vendedores con saldo negativo. Puede cerrar las alertas."
        } else if (coveredCount > 0) {
            "PRIORIDAD • ${alerts.size} VENDEDORES CON SALDO NEGATIVO ($coveredCount con factura generada). Toque para atender o cerrar."
        } else {
            "PRIORIDAD • ${alerts.size} VENDEDORES CON SALDO NEGATIVO EN CAJA: Requieren efectivo para pagar premios y ganancia por porcentaje. Toque para atender."
        }
    }

    Surface(
        onClick = onClick,
        color = RiskRed,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("global_admin_seller_negative_caja_priority_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (coveredCount == alerts.size && coveredCount > 0) {
                    Icons.Default.ReceiptLong
                } else {
                    Icons.Default.ReportProblem
                },
                contentDescription = "Alerta prioritaria de saldo negativo en caja del vendedor",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (allClosable && alerts.size == 1) {
                Surface(
                    onClick = { onCloseAlert?.invoke(first) },
                    color = Color.White,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("global_admin_close_negative_caja_bar_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar alerta roja",
                            tint = RiskRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "CERRAR",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                    }
                }
            } else {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "VER (${alerts.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Solid Red Priority Alert Panel rendered at the very top of Recaudaciones for Administrators
 * showing each Seller whose Caja balance turned negative upon winning-number declaration,
 * with exact required cash, prize payout total, and Seller percentage earnings breakdown.
 * Unlocks "Cerrar Alerta" for the Administrator once the payout invoice sending cash to the
 * Seller has been generated.
 */
@Composable
fun AdminSellerNegativeCajaPriorityPanel(
    alerts: List<FraudAnomalyAlertEntity>,
    overviewsByBoothId: Map<String, BoothCollectionOverview>,
    boothsById: Map<String, BoothEntity>,
    usersById: Map<String, UserEntity>,
    timeZone: TimeZone,
    coveringInvoicesByAlertId: Map<String, CollectionInvoiceEntity> = emptyMap(),
    canForceClose: Boolean = false,
    onCoverBoothInCobros: (boothId: String) -> Unit,
    onResolveAlert: (FraudAnomalyAlertEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    if (alerts.isEmpty()) return
    val dtFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = RiskRed),
        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_seller_negative_caja_solid_red_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Priority Solid Red Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.20f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReportProblem,
                        contentDescription = "Alerta roja prioritaria de saldo negativo",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "ALERTA PRIORITARIA • SALDO NEGATIVO (${alerts.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Vendedor(es) sin efectivo suficiente para premios y ganancia %",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }

            alerts.forEach { alert ->
                val overview = overviewsByBoothId[alert.boothId]
                val booth = overview?.booth ?: boothsById[alert.boothId]
                val seller = overview?.assignedSeller ?: usersById[alert.sellerId]
                val sellerName = overview?.sellerDisplayName
                    ?: seller?.fullName?.ifBlank { "Vendedor" }
                    ?: "Vendedor"
                val boothLabel = booth?.let {
                    if (it.displayBoothCode.isNotBlank()) "${it.name} (${it.displayBoothCode})" else it.name
                } ?: "Puesto"
                val coveringInvoice = coveringInvoicesByAlertId[alert.id]
                val canCloseAlert = coveringInvoice != null || canForceClose

                Surface(
                    color = Color.Black.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_negative_caja_alert_item_${alert.boothId}")
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sellerName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$boothLabel • ${dtFmt.format(Date(alert.createdAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (overview != null && overview.isNegativeBalance) {
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "-${formatMoney(abs(overview.rawBalanceAfterCommission))}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = RiskRed,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (overview != null) {
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    SolidRedAlertKvRow(
                                        label = "Dinero requerido al Administrador:",
                                        value = formatMoney(overview.requiredNegativeCoverAmount),
                                        highlight = true
                                    )
                                    SolidRedAlertKvRow(
                                        label = "Premios por pagar en Caja:",
                                        value = formatMoney(overview.totalPendingPrizes)
                                    )
                                    val commLabel = if (overview.sellerCompensationType == CompensationType.PERCENTAGE) {
                                        "Ganancia por porcentaje (${"%.1f".format(Locale.US, overview.sellerCommissionPct)}%):"
                                    } else {
                                        "Ganancia por porcentaje (Pago Fijo):"
                                    }
                                    SolidRedAlertKvRow(
                                        label = commLabel,
                                        value = formatMoney(overview.sellerCommissionAmount)
                                    )
                                    SolidRedAlertKvRow(
                                        label = "Ventas actuales en Caja:",
                                        value = formatMoney(overview.totalPendingSales)
                                    )
                                }
                            }
                        }

                        Text(
                            text = alert.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.96f)
                        )

                        // Status banner showing whether the payout invoice has been generated
                        if (coveringInvoice != null) {
                            val coverAmt = coveringInvoice.adminNegativeCoverAmount.takeIf { it > 0.005 }
                                ?: coveringInvoice.adminCashOutflowAmount
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("negative_caja_invoice_generated_badge_${alert.boothId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Factura generada",
                                        tint = RiskGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Factura ${coveringInvoice.invoiceFolio} generada (Aporte ${formatMoney(coverAmt)} para pago al vendedor). Ya puede cerrar esta alerta.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskGreen
                                    )
                                }
                            }
                        } else if (!canForceClose) {
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Requiere generar factura",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Genere primero la factura de aporte al vendedor en Cobros para poder cerrar esta alerta roja.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.95f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (coveringInvoice != null) {
                                OutlinedButton(
                                    onClick = { onCoverBoothInCobros(alert.boothId) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.3.dp, Color.White),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("negative_caja_go_cobros_btn_${alert.boothId}")
                                ) {
                                    Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Ir a Cobros",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onResolveAlert(alert) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = RiskRed
                                    ),
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .heightIn(min = 48.dp)
                                        .testTag("negative_caja_ack_btn_${alert.boothId}")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Cerrar Alerta",
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Button(
                                    onClick = { onCoverBoothInCobros(alert.boothId) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = RiskRed
                                    ),
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .heightIn(min = 48.dp)
                                        .testTag("negative_caja_go_cobros_btn_${alert.boothId}")
                                ) {
                                    Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Ir a Cobros (Generar Factura)",
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (canCloseAlert) {
                                    OutlinedButton(
                                        onClick = { onResolveAlert(alert) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(1.3.dp, Color.White),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("negative_caja_ack_btn_${alert.boothId}")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Cerrar Alerta",
                                            fontWeight = FontWeight.Bold,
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
}

/**
 * Full solid-red priority dialog opened from the global top bar so the Administrator
 * can immediately inspect every seller with negative Caja balance, jump straight to Recaudaciones,
 * or close any alert whose payout invoice to send cash to the Seller has already been generated.
 */
@Composable
fun SellerNegativeCajaPriorityDialog(
    alerts: List<FraudAnomalyAlertEntity>,
    boothsById: Map<String, BoothEntity>,
    usersById: Map<String, UserEntity>,
    timeZone: TimeZone,
    coveringInvoicesByAlertId: Map<String, CollectionInvoiceEntity> = emptyMap(),
    canForceClose: Boolean = false,
    onGoToRecaudaciones: () -> Unit,
    onResolveAlert: (FraudAnomalyAlertEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val dtFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = RiskRed,
            border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.84f)
                .testTag("seller_negative_caja_priority_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.22f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReportProblem,
                            contentDescription = "Alerta roja saldo negativo en caja",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "ALERTA PRIORITARIA • SALDO NEGATIVO",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "${alerts.size} vendedor(es) requieren dinero para premios y ganancia %",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.90f)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_negative_caja_priority_dialog_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Minimizar ventana", tint = Color.White)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(alerts, key = { it.id }) { alert ->
                        val booth = boothsById[alert.boothId]
                        val seller = usersById[alert.sellerId]
                        val sellerName = seller?.fullName?.ifBlank { "Vendedor" } ?: "Vendedor"
                        val boothName = booth?.let {
                            if (it.displayBoothCode.isNotBlank()) "${it.name} (${it.displayBoothCode})" else it.name
                        } ?: "Puesto"
                        val coveringInvoice = coveringInvoicesByAlertId[alert.id]
                        val canCloseAlert = coveringInvoice != null || canForceClose

                        Surface(
                            color = Color.Black.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$sellerName • $boothName",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = dtFmt.format(Date(alert.createdAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                Text(
                                    text = alert.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                                if (coveringInvoice != null) {
                                    val coverAmt = coveringInvoice.adminNegativeCoverAmount.takeIf { it > 0.005 }
                                        ?: coveringInvoice.adminCashOutflowAmount
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Factura generada",
                                                tint = RiskGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Factura ${coveringInvoice.invoiceFolio} generada (Aporte ${formatMoney(coverAmt)}). Puede cerrar esta alerta.",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = RiskGreen
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Button(
                                            onClick = { onResolveAlert(alert) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = RiskRed
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("dialog_ack_negative_caja_${alert.id.take(8)}")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Cerrar Alerta", fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                } else if (canCloseAlert) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        OutlinedButton(
                                            onClick = { onResolveAlert(alert) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            border = BorderStroke(1.2.dp, Color.White),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("dialog_ack_negative_caja_${alert.id.take(8)}")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Cerrar Alerta", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = "Requiere generar factura",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Genere la factura de aporte al vendedor en Recaudaciones para habilitar el cierre de esta alerta.",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White.copy(alpha = 0.95f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.3.dp, Color.White),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Minimizar", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onGoToRecaudaciones,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = RiskRed
                        ),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("dialog_go_recaudaciones_negative_caja_btn")
                    ) {
                        Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ir a Recaudaciones", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SolidRedAlertKvRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.Medium,
            color = Color.White.copy(alpha = if (highlight) 1f else 0.90f),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold
            ),
            color = Color.White
        )
    }
}
