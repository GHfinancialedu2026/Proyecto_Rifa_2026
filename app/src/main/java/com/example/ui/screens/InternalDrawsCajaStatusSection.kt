package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CajaDrawPaymentStatus
import com.example.data.local.FinishedDrawRecordEntity
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Reusable status banner/pill displaying the official "Estado Caja Corporativa" field
 * ("Pendiente de pagar a Caja" or "Pagado a Caja") for internal corporate draws with recorded sales.
 */
@Composable
fun EstadoCajaCorporativaBanner(
    status: CajaDrawPaymentStatus,
    subtitleNote: String? = null,
    modifier: Modifier = Modifier
) {
    if (status == CajaDrawPaymentStatus.NOT_APPLICABLE) return
    val isPending = status == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
    val accentColor = if (isPending) RiskAmber else RiskGreen
    val bgColor = if (isPending) RiskAmberContainer.copy(alpha = 0.65f) else RiskGreenContainer.copy(alpha = 0.65f)
    val textColor = if (isPending) DeepInkText else RiskGreen

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.78f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isPending) "estado_caja_corporativa_pending" else "estado_caja_corporativa_paid")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isPending) Icons.Default.AccountBalanceWallet else Icons.Default.Verified,
                contentDescription = "Estado Caja Corporativa: ${status.labelEs}",
                tint = if (isPending) RiskAmber else RiskGreen,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Estado Caja Corporativa: ${status.labelEs}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = textColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitleNote.isNullOrBlank()) {
                    Text(
                        text = subtitleNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Corporate Internal Finished Draws — "Estado Caja Corporativa" Control Panel.
 * Tracks every finished internal draw with recorded sales:
 * - Starts automatically as "Pendiente de pagar a Caja" once its cutoff time finishes with sales.
 * - Remains "Pendiente de pagar a Caja" even after the Administrator collects cash from the Seller.
 * - Transitions to "Pagado a Caja" ONLY when the Administrator delivers the money to the Caja department.
 */
fun LazyListScope.internalDrawsCajaPaymentStatusItems(
    internalFinishedRecords: List<FinishedDrawRecordEntity>,
    timeZone: TimeZone,
    keyPrefix: String = "internal_draws_caja"
) {
    item(key = "${keyPrefix}_root") {
        InternalDrawsCajaPaymentStatusContent(
            records = internalFinishedRecords.filter { it.isInternalCorporate && it.totalSold > 0.0 },
            timeZone = timeZone,
            keyPrefix = keyPrefix
        )
    }
}

@Composable
private fun InternalDrawsCajaPaymentStatusContent(
    records: List<FinishedDrawRecordEntity>,
    timeZone: TimeZone,
    keyPrefix: String
) {
    var statusFilter by remember { mutableStateOf(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name) }

    val pendingRecords = remember(records) { records.filter { it.isPendingCajaPayment } }
    val paidRecords = remember(records) { records.filter { it.isPaidToCaja } }
    val filtered = remember(records, statusFilter) {
        when (statusFilter) {
            CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name -> pendingRecords
            CajaDrawPaymentStatus.PAID_TO_CAJA.name -> paidRecords
            else -> records
        }
    }
    val pendingSalesTotal = remember(pendingRecords) { pendingRecords.sumOf { it.totalSold } }
    val paidSalesTotal = remember(paidRecords) { paidRecords.sumOf { it.totalSold } }
    val dateTimeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${keyPrefix}_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "Estado Caja Corporativa • Sorteos con Venta",
            subtitle = "Todo sorteo interno finalizado con ventas queda en \"Pendiente de pagar a Caja\" hasta que el Administrador entregue el dinero a Caja"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMetricCard(
                title = "Pend. Pagar a Caja",
                value = "${pendingRecords.size}",
                subtitle = "Venta: ${formatMoney(pendingSalesTotal)}",
                icon = Icons.Default.PendingActions,
                accentColor = RiskAmber,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Pagado a Caja",
                value = "${paidRecords.size}",
                subtitle = "Venta: ${formatMoney(paidSalesTotal)}",
                icon = Icons.Default.Verified,
                accentColor = RiskGreen,
                modifier = Modifier.weight(1f)
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val filters = listOf(
                Triple(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, "Pendiente de pagar a Caja (${pendingRecords.size})", "${keyPrefix}_filter_pending"),
                Triple(CajaDrawPaymentStatus.PAID_TO_CAJA.name, "Pagado a Caja (${paidRecords.size})", "${keyPrefix}_filter_paid"),
                Triple("ALL", "Todos (${records.size})", "${keyPrefix}_filter_all")
            )
            items(filters, key = { it.first }) { (key, label, tag) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag(tag)
                )
            }
        }

        if (filtered.isEmpty()) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircleOutline,
                        contentDescription = null,
                        tint = if (statusFilter == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (statusFilter == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name) {
                            "No hay sorteos corporativos internos pendientes de pagar a Caja."
                        } else {
                            "No hay registros de sorteos en este estado."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.take(40).forEach { rec ->
                    InternalDrawCajaRecordCard(
                        record = rec,
                        paidAtFormatted = rec.paidToCajaAt?.let { dateTimeFmt.format(Date(it)) }
                    )
                }
                if (filtered.size > 40) {
                    Text(
                        text = "Mostrando los 40 registros más recientes de ${filtered.size} sorteos.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun InternalDrawCajaRecordCard(
    record: FinishedDrawRecordEntity,
    paidAtFormatted: String?
) {
    val isPendingCaja = record.isPendingCajaPayment
    val borderColor = if (isPendingCaja) RiskAmber.copy(alpha = 0.72f) else RiskGreen.copy(alpha = 0.65f)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("internal_draw_caja_card_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(record.drawColorHex)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = record.winningNumber ?: record.cutoffTime,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${record.drawName} • ${record.shiftDayKey}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${record.boothName} • Vendedor: ${record.sellerName} • Admin: ${record.adminName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = if (record.isCollected) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (record.isCollected) "Cobrado Admin" else "Pend. Admin",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (record.isCollected) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Venta: ${formatMoney(record.totalSold)} (${record.playCount} jug.)",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Premio: ${formatMoney(record.equivalentPrize)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (record.equivalentPrize > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            EstadoCajaCorporativaBanner(
                status = record.cajaPaymentStatusEnum,
                subtitleNote = when {
                    isPendingCaja && record.isCollected ->
                        "El Administrador ya cobró al vendedor, pero aún no ha entregado el dinero al departamento de Caja"
                    isPendingCaja ->
                        "Sorteo finalizado con ventas • Esperando cobro y entrega del Administrador a Caja"
                    paidAtFormatted != null ->
                        "Entregado al departamento de Caja el $paidAtFormatted"
                    else ->
                        "Entregado y liquidado en el departamento de Caja"
                }
            )
        }
    }
}
