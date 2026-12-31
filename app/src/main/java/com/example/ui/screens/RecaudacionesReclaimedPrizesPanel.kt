package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.data.local.ReclaimedPendingPrizeEntity
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class ReclaimedPrizesPeriodMetrics(
    val totalCount: Int,
    val totalAmount: Double,
    val heldByAdminCount: Int,
    val heldByAdminAmount: Double,
    val deliveredToCajaCount: Int,
    val deliveredToCajaAmount: Double,
    val pendingSellerPaymentCount: Int,
    val pendingSellerPaymentAmount: Double,
    val closedOrReturnedCount: Int,
    val closedOrReturnedAmount: Double
)

internal fun computeReclaimedPrizesPeriodMetrics(
    prizes: List<ReclaimedPendingPrizeEntity>
): ReclaimedPrizesPeriodMetrics {
    val heldByAdmin = prizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
    }
    val deliveredToCaja = prizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
    }
    val pendingSeller = prizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT
    }
    val closed = prizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT
    }
    return ReclaimedPrizesPeriodMetrics(
        totalCount = prizes.size,
        totalAmount = prizes.sumOf { it.prizeAmount },
        heldByAdminCount = heldByAdmin.size,
        heldByAdminAmount = heldByAdmin.sumOf { it.prizeAmount },
        deliveredToCajaCount = deliveredToCaja.size,
        deliveredToCajaAmount = deliveredToCaja.sumOf { it.prizeAmount },
        pendingSellerPaymentCount = pendingSeller.size,
        pendingSellerPaymentAmount = pendingSeller.sumOf { it.prizeAmount },
        closedOrReturnedCount = closed.size,
        closedOrReturnedAmount = closed.sumOf { it.prizeAmount }
    )
}

/**
 * Independent summary panel inside Recaudaciones → Recaudaciones (styled like the
 * "Entradas y Salidas de Dinero" accounting card) displaying unpaid winning-ticket prizes
 * from already-collected draws required from sellers within the active search interval,
 * separating cash still in Administrator's hands vs delivered to Caja, with direct access
 * to the Administrator's full Reclaimed Prizes History.
 */
@Composable
internal fun RecaudacionesReclaimedPrizesIndependentPanel(
    filteredPrizes: List<ReclaimedPendingPrizeEntity>,
    allScopedPrizesCount: Int,
    periodDisplayLabel: String,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = remember(filteredPrizes) { computeReclaimedPrizesPeriodMetrics(filteredPrizes) }
    val headerColor = ImperialTeal
    val onHeaderColor = panelHeaderContentColor(headerColor)

    val adminHandsText = formatMoney(metrics.heldByAdminAmount)
    val cajaDeliveredText = formatMoney(metrics.deliveredToCajaAmount)
    val totalReclaimedText = formatMoney(metrics.totalAmount)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.8.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("recaudaciones_reclaimed_prizes_independent_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Solid Header Strip (matching Contabilidad de Caja card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 13.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Premios requeridos no pagados",
                        tint = onHeaderColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Premios Requeridos (Sorteos Cobrados)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeaderColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(color = onHeaderColor.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "${metrics.totalCount} Bol.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeaderColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Hero Total Banner: Total money of unpaid prizes required from sellers (already-collected draws)
                Surface(
                    color = ImperialTeal.copy(alpha = 0.11f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.4.dp, ImperialTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recaudaciones_reclaimed_total_box")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Total Premios Requeridos No Pagados (Sorteos Cobrados)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FinanceAutoFitMoneyText(
                            text = totalReclaimedText,
                            color = ImperialTeal,
                            maxFontSize = 21.sp,
                            minFontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Consulta: $periodDisplayLabel • ${metrics.totalCount} premio(s) requerido(s) al vendedor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Dual Side-by-Side Boxes (Matching Entradas / Salidas layout):
                // Left: En Manos del Administrador | Right: Entregados al Depto. de Caja
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = RiskAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, RiskAmber),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recaudaciones_reclaimed_in_admin_hands_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "En Manos del Admin",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FinanceAutoFitMoneyText(
                                text = adminHandsText,
                                color = RiskAmber,
                                maxFontSize = 16.sp,
                                minFontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${metrics.heldByAdminCount} premio(s) retenidos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, RiskGreen),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recaudaciones_reclaimed_delivered_caja_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Entregados a Caja",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FinanceAutoFitMoneyText(
                                text = cajaDeliveredText,
                                color = RiskGreen,
                                maxFontSize = 16.sp,
                                minFontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${metrics.deliveredToCajaCount} premio(s) en Caja",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Secondary breakdown strip for Pending Seller Payment & Closed/Returned items (if any)
                if (metrics.pendingSellerPaymentCount > 0 || metrics.closedOrReturnedCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pend. Pago Vendedor (${metrics.pendingSellerPaymentCount})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatMoney(metrics.pendingSellerPaymentAmount),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Revertidos / Desc. (${metrics.closedOrReturnedCount})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatMoney(metrics.closedOrReturnedAmount),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Direct Access Button to Administrator Reclaimed Prizes History
                Button(
                    onClick = onOpenHistory,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("recaudaciones_open_reclaimed_history_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Abrir historial de premios requeridos",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Historial de Premios Requeridos ($allScopedPrizesCount)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private enum class ReclaimedHistoryStatusFilter(val labelEs: String) {
    ALL("Todos"),
    ADMIN_HANDS("En Manos Admin"),
    CAJA_DELIVERED("Entregados a Caja"),
    PENDING_SELLER("Pend. Vendedor"),
    CLOSED("Revertidos / Desc.")
}

/**
 * Full-screen/large modal showing the chronological history of unpaid prizes required
 * by the Administrator, supporting toggle between Active Search Period and Full History,
 * plus status filtering (All, En Manos Admin, Entregados a Caja, Pend. Vendedor, Cerrados).
 */
@Composable
internal fun AdminReclaimedPrizesHistoryDialog(
    periodPrizes: List<ReclaimedPendingPrizeEntity>,
    allScopedPrizes: List<ReclaimedPendingPrizeEntity>,
    periodDisplayLabel: String,
    timeZone: TimeZone,
    onInspectTicketClick: ((ReclaimedPendingPrizeEntity) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var showAllHistory by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf(ReclaimedHistoryStatusFilter.ALL) }

    val activeSource = if (showAllHistory) allScopedPrizes else periodPrizes
    val metrics = remember(activeSource) { computeReclaimedPrizesPeriodMetrics(activeSource) }

    val displayedItems = remember(activeSource, statusFilter) {
        val filtered = when (statusFilter) {
            ReclaimedHistoryStatusFilter.ALL -> activeSource
            ReclaimedHistoryStatusFilter.ADMIN_HANDS -> activeSource.filter {
                it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
            }
            ReclaimedHistoryStatusFilter.CAJA_DELIVERED -> activeSource.filter {
                it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
            }
            ReclaimedHistoryStatusFilter.PENDING_SELLER -> activeSource.filter {
                it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT
            }
            ReclaimedHistoryStatusFilter.CLOSED -> activeSource.filter {
                it.statusEnum == ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT
            }
        }
        filtered.sortedByDescending { it.createdAt }
    }

    val dtFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("admin_reclaimed_prizes_history_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Dialog Top Header
                val headerBg = MaterialTheme.colorScheme.primary
                val onHeader = panelHeaderContentColor(headerBg)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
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
                            imageVector = Icons.Default.History,
                            contentDescription = "Historial",
                            tint = onHeader,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Historial de Premios Requeridos",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = onHeader,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (showAllHistory) "Historial Completo (${allScopedPrizes.size})" else "Período: $periodDisplayLabel (${periodPrizes.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = onHeader.copy(alpha = 0.88f)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_reclaimed_history_dialog_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar historial", tint = onHeader)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Scope toggle: Period vs Full History
                    item(key = "history_scope_toggle") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ColoredSubmenuChip(
                                selected = !showAllHistory,
                                onClick = { showAllHistory = false },
                                label = "Período (${periodPrizes.size})",
                                icon = Icons.Default.DateRange,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_scope_period_chip")
                            )
                            ColoredSubmenuChip(
                                selected = showAllHistory,
                                onClick = { showAllHistory = true },
                                label = "Todo (${allScopedPrizes.size})",
                                icon = Icons.Default.AllInclusive,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_scope_all_chip")
                            )
                        }
                    }

                    // Summary strip inside history
                    item(key = "history_summary_strip") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FinanceMetricBox(
                                label = "Total Requerido",
                                value = formatMoney(metrics.totalAmount),
                                subtitle = "${metrics.totalCount} boleto(s)",
                                accentColor = ImperialTeal,
                                modifier = Modifier.weight(1f)
                            )
                            FinanceMetricBox(
                                label = "En Manos Admin",
                                value = formatMoney(metrics.heldByAdminAmount),
                                subtitle = "${metrics.heldByAdminCount} bol.",
                                accentColor = RiskAmber,
                                modifier = Modifier.weight(1f)
                            )
                            FinanceMetricBox(
                                label = "Entregados Caja",
                                value = formatMoney(metrics.deliveredToCajaAmount),
                                subtitle = "${metrics.deliveredToCajaCount} bol.",
                                accentColor = RiskGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Status filter chips
                    item(key = "history_status_filters") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ReclaimedHistoryStatusFilter.entries, key = { it.name }) { filter ->
                                val filterIcon = when (filter) {
                                    ReclaimedHistoryStatusFilter.ALL -> Icons.Default.Apps
                                    ReclaimedHistoryStatusFilter.ADMIN_HANDS -> Icons.Default.PanTool
                                    ReclaimedHistoryStatusFilter.CAJA_DELIVERED -> Icons.Default.CheckCircle
                                    ReclaimedHistoryStatusFilter.PENDING_SELLER -> Icons.Default.HourglassTop
                                    ReclaimedHistoryStatusFilter.CLOSED -> Icons.Default.Undo
                                }
                                ColoredSubmenuChip(
                                    selected = statusFilter == filter,
                                    onClick = { statusFilter = filter },
                                    label = filter.labelEs,
                                    icon = filterIcon,
                                    modifier = Modifier.testTag("history_status_filter_${filter.name.lowercase(Locale.ROOT)}")
                                )
                            }
                        }
                    }

                    if (displayedItems.isEmpty()) {
                        item(key = "history_empty_state") {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "No hay premios requeridos registrados con este filtro.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(displayedItems, key = { it.id }) { prize ->
                            val statusColor = when (prize.statusEnum) {
                                ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN,
                                ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC -> RiskAmber
                                ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM -> InfoBlue
                                ReclaimedPrizeCustodyStatus.HELD_BY_CAJA,
                                ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA -> RiskGreen
                                ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT -> RiskRed
                                ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER,
                                ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT -> ImperialTeal
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("history_reclaimed_item_${prize.id}")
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
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                color = statusColor.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = prize.statusEnum.labelEs,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = statusColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = formatMoney(prize.prizeAmount),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = statusColor
                                        )
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(7.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Código Factura: ${prize.sourceInvoiceFolio.ifBlank { "Sin código" }}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = dtFmt.format(Date(prize.createdAt)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${prize.drawName} (${prize.drawDateDisplay}) • N° ${prize.winningNumber} • Bol. ${prize.shortFolio}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Puesto: ${prize.boothName} • Vendedor: ${prize.sellerName} • Admin: ${prize.adminName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (onInspectTicketClick != null) {
                                        OutlinedButton(
                                            onClick = { onInspectTicketClick(prize) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("history_view_ticket_btn_${prize.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ConfirmationNumber,
                                                contentDescription = "Ver detalle completo del boleto",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Ver Boleto Completo", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_close_reclaimed_history_btn")
                    ) {
                        Text("Cerrar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
