package com.example.ui.screens

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BoothEntity
import com.example.data.local.CollectionInvoiceEntity
import com.example.data.local.CollectionInvoiceStatus
import com.example.data.local.CompensationType
import com.example.data.local.PrizePayoutStatus
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.local.ReclaimedPrizeReturnInvoiceEntity
import com.example.data.local.ReclaimedPrizeReturnInvoiceStatus
import com.example.data.local.UserRole
import com.example.data.repository.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.formatMoney
import com.example.ui.components.notificationBodyTintColor
import com.example.ui.components.notificationHeaderColor
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

fun LazyListScope.sellerCajaItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onOpenWinners: () -> Unit
) {
    item {
        SellerCajaContent(
            uiState = uiState,
            viewModel = viewModel,
            myBooth = myBooth,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            onOpenWinners = onOpenWinners
        )
    }
}

private fun formatSignedCordobas(amount: Double): String =
    com.example.data.repository.formatNetCordobas(amount)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellerCajaContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onOpenWinners: () -> Unit
) {
    var selectedDatePreset by remember { mutableStateOf(SellerDrawDatePreset.ALL) }
    var customStartMillis by remember {
        mutableStateOf(
            SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis - 7L * 86_400_000L, timeZone)
        )
    }
    var customEndMillis by remember {
        mutableStateOf(SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis, timeZone))
    }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var selectedStatusFilter by remember { mutableStateOf(CajaDrawStatusFilter.PENDING) }
    var showCollectedPendingDialog by remember { mutableStateOf(false) }
    var showPaidInvoicesDialog by remember { mutableStateOf(false) }
    var invoiceToPay by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var invoiceToReport by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var prizeReturnToView by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }
    var prizeReturnToConfirm by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }

    val sellerPendingInvoices = uiState.pendingSellerCollectionInvoices
    val sellerDiscountPendingInvoices = uiState.sellerDiscountPendingReviewInvoices
    val sellerPendingPrizeReturnInvoices = uiState.pendingSellerPrizeReturnInvoices
    val sellerConfirmedPrizeReturnInvoices = remember(uiState.scopedReclaimedPrizeReturnInvoices) {
        uiState.scopedReclaimedPrizeReturnInvoices
            .filter { it.isConfirmedBySeller }
            .sortedByDescending { it.sellerConfirmedAt ?: it.updatedAt }
    }
    val sellerPaidOrPendingConfirmInvoices = remember(uiState.scopedCollectionInvoices) {
        uiState.scopedCollectionInvoices
            .filter { it.isPaidOrBeyond }
            .sortedByDescending { it.sellerPaidAt ?: it.createdAt }
    }

    val dateFormatter = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val allBoothDrawRows = remember(
        myBooth?.id,
        myBooth?.boothCode,
        uiState.activeTenantId,
        uiState.scopedFinishedDrawRecords,
        uiState.scopedDraws,
        uiState.booths,
        uiState.users,
        uiState.tickets,
        uiState.dailyDrawRegistry,
        uiState.scopedRotatorCashCollections,
        uiState.winningNumberSales,
        serverNowMillis / 30_000L,
        timeZone.id
    ) {
        SellerCajaEngine.buildBoothDrawRows(
            booth = myBooth,
            tenantId = uiState.activeTenantId,
            persistedFinishedRecords = uiState.scopedFinishedDrawRecords,
            draws = uiState.scopedDraws,
            booths = uiState.booths,
            users = uiState.users,
            tickets = uiState.tickets,
            dailyRegistry = uiState.dailyDrawRegistry,
            rotatorCashCollections = uiState.scopedRotatorCashCollections,
            winningNumberSales = uiState.winningNumberSales,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val (effectiveStartMillis, effectiveEndMillis) = remember(
        selectedDatePreset,
        customStartMillis,
        customEndMillis,
        serverNowMillis / 60_000L,
        timeZone.id
    ) {
        when (selectedDatePreset) {
            SellerDrawDatePreset.ALL -> null to null
            SellerDrawDatePreset.CUSTOM -> {
                val low = minOf(customStartMillis, customEndMillis)
                val high = maxOf(customStartMillis, customEndMillis)
                low to high
            }
            else -> {
                val days = selectedDatePreset.daysBack ?: 0
                val start = SellerFinishedDrawsEngine.startOfDayMillis(
                    serverNowMillis - days.toLong() * 86_400_000L,
                    timeZone
                )
                val end = SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis, timeZone)
                start to end
            }
        }
    }

    val dateScopedRows = remember(allBoothDrawRows, effectiveStartMillis, effectiveEndMillis, timeZone.id) {
        SellerCajaEngine.filterBoothDrawRows(
            rows = allBoothDrawRows,
            startDateMillis = effectiveStartMillis,
            endDateMillis = effectiveEndMillis,
            statusFilter = CajaDrawStatusFilter.ALL,
            timeZone = timeZone
        )
    }

    val filteredRows = remember(dateScopedRows, selectedStatusFilter, timeZone.id) {
        SellerCajaEngine.filterBoothDrawRows(
            rows = dateScopedRows,
            startDateMillis = null,
            endDateMillis = null,
            statusFilter = selectedStatusFilter,
            timeZone = timeZone
        )
    }

    val summary = remember(filteredRows, dateScopedRows) {
        SellerCajaEngine.computeSummary(
            filteredRows = filteredRows,
            dateScopedRows = dateScopedRows
        )
    }

    val boothAssignedSeller = remember(myBooth?.assignedSellerId, uiState.users, uiState.currentUser) {
        uiState.users.firstOrNull { it.id == myBooth?.assignedSellerId } ?: uiState.currentUser
    }

    val collectedSettlement = remember(
        filteredRows,
        sellerPaidOrPendingConfirmInvoices,
        boothAssignedSeller?.compensationType,
        boothAssignedSeller?.commissionPct
    ) {
        SellerCajaEngine.computeCollectedSettlementSummary(
            collectedRows = filteredRows,
            paidInvoices = sellerPaidOrPendingConfirmInvoices,
            sellerCompensationType = boothAssignedSeller?.compEnum ?: CompensationType.FIXED,
            sellerCommissionPct = boothAssignedSeller?.commissionPct ?: 0.0
        )
    }

    val pendingTicketsInCollectedDraws = remember(
        myBooth?.id,
        myBooth?.boothCode,
        uiState.activeTenantId,
        allBoothDrawRows,
        uiState.tickets,
        uiState.scopedDraws,
        uiState.users,
        uiState.dailyDrawRegistry,
        uiState.scopedFinishedDrawRecords,
        serverNowMillis / 30_000L,
        timeZone.id
    ) {
        SellerCajaEngine.findPendingPayoutTicketsInCollectedDraws(
            booth = myBooth,
            tenantId = uiState.activeTenantId,
            allBoothDrawRows = allBoothDrawRows,
            tickets = uiState.tickets,
            draws = uiState.scopedDraws,
            users = uiState.users,
            dailyRegistry = uiState.dailyDrawRegistry,
            persistedFinishedRecords = uiState.scopedFinishedDrawRecords,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }
    val pendingInCollectedTotalPrize = remember(pendingTicketsInCollectedDraws) {
        pendingTicketsInCollectedDraws.sumOf { it.prizeAmount }
    }

    val accountingOverview = remember(
        allBoothDrawRows,
        pendingTicketsInCollectedDraws,
        boothAssignedSeller?.compensationType,
        boothAssignedSeller?.commissionPct
    ) {
        SellerCajaEngine.computeSellerAccountingOverview(
            allBoothDrawRows = allBoothDrawRows,
            pendingTicketsInCollectedDraws = pendingTicketsInCollectedDraws,
            sellerCompensationType = boothAssignedSeller?.compEnum ?: CompensationType.FIXED,
            sellerCommissionPct = boothAssignedSeller?.commissionPct ?: 0.0
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_caja_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Caja del Puesto",
            subtitle = if (myBooth != null) {
                "${myBooth.name} (${myBooth.displayBoothCode}) • Incluye sorteos de Vendedor y Rotador"
            } else {
                "Sin puesto asignado para consultar movimientos de caja"
            }
        )

        if (myBooth == null) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = RiskAmber,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Tu usuario aún no tiene un puesto asignado. Cuando tu Administrador te asigne un puesto, aquí verás el control completo de caja de todos sus sorteos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        // 00A. Independent Reclaimed Prize Return Invoices awaiting Seller Confirmation
        if (sellerPendingPrizeReturnInvoices.isNotEmpty()) {
            sellerPendingPrizeReturnInvoices.forEach { retInv ->
                val retHeaderColor = notificationHeaderColor(SystemNotificationKind.CONFIRMATION_SUCCESS)
                val retOnHeader = panelHeaderContentColor(retHeaderColor)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(2.dp, retHeaderColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_caja_prize_return_card_${retInv.id}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(retHeaderColor)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Factura de devolución de premio por confirmar",
                                    tint = retOnHeader,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "DEVOLUCIÓN DE PREMIO • POR CONFIRMAR",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = retOnHeader,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = formatMoney(retInv.prizeAmount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = retOnHeader
                            )
                        }
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Factura ${retInv.returnInvoiceFolio} • Boleto ${retInv.shortFolio} (#${retInv.winningNumber})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sorteo: ${retInv.drawName} (${retInv.drawDateDisplay}) • Emitida por Admin ${retInv.adminName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (retInv.reasonNote.isNotBlank()) {
                                Text(
                                    text = "Detalle: ${retInv.reasonNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { prizeReturnToView = retInv },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("seller_view_prize_return_btn_${retInv.id}")
                                ) {
                                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Ver Factura", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { prizeReturnToConfirm = retInv },
                                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .heightIn(min = 48.dp)
                                        .testTag("seller_confirm_prize_return_btn_${retInv.id}")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Confirmar Recibido", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 00. Priority Message from Administrator: Paid Invoice Confirmed ("Pago Recibido" -> Confirmation Green)
        val priorityConfirmedInvoices = uiState.unacknowledgedSellerConfirmedInvoices
        if (priorityConfirmedInvoices.isNotEmpty()) {
            priorityConfirmedInvoices.forEach { confirmedInv ->
                val confirmHeaderColor = notificationHeaderColor(SystemNotificationKind.CONFIRMATION_SUCCESS)
                val confirmOnHeader = panelHeaderContentColor(confirmHeaderColor)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = notificationBodyTintColor(SystemNotificationKind.CONFIRMATION_SUCCESS)),
                    border = BorderStroke(2.dp, confirmHeaderColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_caja_priority_confirmed_card_${confirmedInv.id}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(confirmHeaderColor)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MarkEmailRead,
                                    contentDescription = "Mensaje de prioridad pago confirmado",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "MENSAJE DE PRIORIDAD • PAGO CONFIRMADO",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Pago Recibido",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Tu factura pagada ${confirmedInv.invoiceFolio} (${formatMoney(confirmedInv.finalPayableAmount)}) ya fue confirmada por el Administrador ${confirmedInv.adminConfirmedByName.ifBlank { confirmedInv.adminName }}.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Estado actualizado automáticamente en tu departamento de Vendedor • ${confirmedInv.pendingDrawsCount} sorteo(s) liquidados.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.82f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { invoiceToReport = confirmedInv },
                                    border = BorderStroke(1.2.dp, confirmHeaderColor),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("seller_priority_confirmed_report_btn_${confirmedInv.id}")
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = confirmHeaderColor)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ver Reporte", color = confirmHeaderColor, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { viewModel.acknowledgeSellerConfirmedInvoice(confirmedInv.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = confirmHeaderColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("seller_priority_confirmed_ack_btn_${confirmedInv.id}")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Entendido", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 0. Incoming Administrator Collection Invoice Notifications (blinking red-orange every second until paid)
        if (sellerPendingInvoices.isNotEmpty()) {
            sellerPendingInvoices.forEach { pendingInv ->
                val isNeg = pendingInv.isNegativeBalance
                val hasReclaimedPrizes = pendingInv.reclaimedPendingPrizesAmount > 0.005 || pendingInv.reclaimedPendingPrizesCount > 0
                val blinkTransition = rememberInfiniteTransition(label = "seller_pending_invoice_card_blink_${pendingInv.id}")
                val pendingHeaderColor by blinkTransition.animateColor(
                    initialValue = Color(0xFFFF3D00),
                    targetValue = Color(0xFFBF360C),
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "seller_pending_invoice_header_color_${pendingInv.id}"
                )
                val pendingBodyColor by blinkTransition.animateColor(
                    initialValue = Color(0xFFFFE5DC),
                    targetValue = Color(0xFFFFF5F2),
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "seller_pending_invoice_body_color_${pendingInv.id}"
                )
                val pendingOnHeader = Color.White
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = pendingBodyColor
                    ),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(width = 2.dp, color = pendingHeaderColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_caja_pending_invoice_card_${pendingInv.id}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Colored top header separating header from invoice body
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(pendingHeaderColor)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Notificación de factura de cobro",
                                    tint = pendingOnHeader,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isNeg) "Factura con Saldo Negativo (C$ 0)" else "Factura de Cobro del Administrador",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = pendingOnHeader,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Surface(color = pendingOnHeader.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = pendingInv.statusEnum.sellerLabelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = pendingOnHeader,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                        Text(
                            text = "${pendingInv.invoiceFolio} • Emitida por ${pendingInv.adminName} • ${pendingInv.pendingDrawsCount} sorteo(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInkText
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ventas: ${formatMoney(pendingInv.totalSales)}", style = MaterialTheme.typography.labelSmall, color = DeepInkText)
                            Text("Premios: -${formatMoney(pendingInv.totalPrizes)}", style = MaterialTheme.typography.labelSmall, color = RiskRed)
                            Text(
                                text = if (pendingInv.sellerCompEnum == CompensationType.PERCENTAGE) {
                                    "Com. (${"%.0f".format(pendingInv.sellerCommissionPct)}%): -${formatMoney(pendingInv.sellerCommissionAmount)}"
                                } else {
                                    "Com.: C$ 0"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText
                            )
                        }

                        // Highlighted Callout when Administrator attached pending-payout prizes from already-collected draws
                        if (hasReclaimedPrizes) {
                            Surface(
                                color = RiskRedContainer.copy(alpha = 0.82f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.5.dp, RiskRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("seller_pending_invoice_reclaimed_prizes_banner_${pendingInv.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = "Retiro de premios pendientes cargado",
                                                tint = RiskRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "INCLUYE RETIRO DE PREMIOS PENDIENTES",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = RiskRed
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            color = RiskRed,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "+${formatMoney(pendingInv.reclaimedPendingPrizesAmount)}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${pendingInv.reclaimedPendingPrizesCount} boleto(s) ganador(es) pendiente(s) de sorteos ya cobrados cargado(s) en esta factura.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText
                                    )
                                    if (pendingInv.reclaimedPendingPrizeFoliosCsv.isNotBlank()) {
                                        Text(
                                            text = "Boletos: ${pendingInv.reclaimedPendingPrizeFoliosCsv}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                            color = RiskRed
                                        )
                                    }
                                    Text(
                                        text = "Al aceptar el pago, estos premios pasarán a estado: Retenido por el Administrador.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = DeepInkText.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }

                        if (isNeg) {
                            Text(
                                text = "Aporte entregado por Administrador: ${formatMoney(pendingInv.adminNegativeCoverAmount)} -> Factura saldada en C$ 0. Presiona para confirmar recepción.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInkText
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Total Factura (antes de descuentos):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = formatMoney(pendingInv.finalPayableAmount),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = ImperialTeal
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { invoiceToReport = pendingInv },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_view_pending_invoice_report_${pendingInv.id}")
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reporte")
                            }
                            Button(
                                onClick = { invoiceToPay = pendingInv },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isNeg) RiskGreen else ImperialTeal),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_pay_invoice_btn_${pendingInv.id}")
                            ) {
                                Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isNeg) "Confirmar Recepción (C$ 0)" else "Pagar Factura",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        }
                    }
                }
            }
        }

        // 0B. Invoices sent by Seller for Admin Discount Validation (payment blocked until Admin resolves & resends)
        if (sellerDiscountPendingInvoices.isNotEmpty()) {
            sellerDiscountPendingInvoices.forEach { reviewInv ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = RiskAmberContainer.copy(alpha = 0.52f)),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(2.dp, RiskAmber),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_discount_pending_review_card_${reviewInv.id}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(RiskAmber)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassTop,
                                    contentDescription = "Descuento en validación",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Factura en Validación Admin",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(color = Color.White.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = reviewInv.statusEnum.sellerLabelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${reviewInv.invoiceFolio} • Enviada a ${reviewInv.adminName} para validar descuento",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Descuento propuesto: -${formatMoney(reviewInv.sellerDiscountAmount)} (${reviewInv.sellerDiscountDetail.ifBlank { "En revisión" }})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Nuevo total propuesto: ${formatMoney(reviewInv.finalPayableAmount)} • No puedes pagar hasta que el Administrador acepte o elimine el descuento y reenvíe la factura.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { invoiceToReport = reviewInv },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("seller_view_review_invoice_report_${reviewInv.id}")
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reporte")
                                }
                                Button(
                                    enabled = false,
                                    onClick = {},
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("seller_pay_disabled_review_btn_${reviewInv.id}")
                                ) {
                                    Text("En Validación Admin...")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. Resumen Contable de Caja: Dinero en Mano por Retirar (Rojo/Verde), Premios No Cobrados, Pagados, Tickets No Pagados Cobrados y Comisión
        SellerCajaSummaryPanel(
            summary = summary,
            accounting = accountingOverview,
            statusFilter = selectedStatusFilter,
            collectedSettlement = collectedSettlement,
            sellerCompType = boothAssignedSeller?.compEnum ?: CompensationType.FIXED,
            onOpenCollectedPendingTickets = { showCollectedPendingDialog = true }
        )

        // 2. Access Card: Pending-payout tickets belonging to draws already COLLECTED by the Administrator
        val pendingCollectedAccent = if (pendingTicketsInCollectedDraws.isNotEmpty()) RiskAmber else MaterialTheme.colorScheme.primary
        Card(
            onClick = { showCollectedPendingDialog = true },
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = if (pendingTicketsInCollectedDraws.isNotEmpty()) {
                    RiskAmberContainer.copy(alpha = 0.42f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            border = BorderStroke(1.7.dp, pendingCollectedAccent),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("seller_caja_collected_pending_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (pendingTicketsInCollectedDraws.isNotEmpty()) RiskAmber else ImperialTeal.copy(alpha = 0.18f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PendingActions,
                            contentDescription = "Boletos pendientes por pagar de sorteos cobrados",
                            tint = if (pendingTicketsInCollectedDraws.isNotEmpty()) Color.White else ImperialTeal,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Boletos Pendientes por Pagar",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = if (pendingTicketsInCollectedDraws.isNotEmpty()) RiskRed else RiskGreen,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${pendingTicketsInCollectedDraws.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = if (pendingTicketsInCollectedDraws.isNotEmpty()) {
                            "De sorteos cobrados por el Administrador • Total: ${formatMoney(pendingInCollectedTotalPrize)}"
                        } else {
                            "Sin boletos pendientes en sorteos cobrados por el Administrador"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Ver listado",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2B. Access Card: Popup Registry of Paid Collection Invoices Issued by the Administrator
        val pendingConfirmCount = remember(sellerPaidOrPendingConfirmInvoices) {
            sellerPaidOrPendingConfirmInvoices.count {
                it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM
            }
        }
        val confirmedPaidCount = sellerPaidOrPendingConfirmInvoices.size - pendingConfirmCount
        val totalPaidInvoicesAmount = remember(sellerPaidOrPendingConfirmInvoices) {
            sellerPaidOrPendingConfirmInvoices.sumOf { it.finalPayableAmount }
        }
        val paidInvoicesAccent = if (pendingConfirmCount > 0) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.primary
        Card(
            onClick = { showPaidInvoicesDialog = true },
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = if (pendingConfirmCount > 0) {
                    InfoBlue.copy(alpha = 0.10f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            border = BorderStroke(1.7.dp, paidInvoicesAccent),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("seller_caja_paid_invoices_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (pendingConfirmCount > 0) InfoBlue else ImperialTeal,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = "Registro de facturas pagadas",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Registro de Facturas Pagadas",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = if (pendingConfirmCount > 0) InfoBlue else ImperialTeal,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${sellerPaidOrPendingConfirmInvoices.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = when {
                            sellerPaidOrPendingConfirmInvoices.isEmpty() ->
                                "Aún no hay facturas pagadas emitidas por el Administrador"
                            pendingConfirmCount > 0 ->
                                "$pendingConfirmCount por confirmar • $confirmedPaidCount pago recibido • Toca para consultar"
                            else ->
                                "Emitidas por el Administrador • Total pagado: ${formatMoney(totalPaidInvoicesAmount)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Abrir registro de facturas pagadas",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3. Date Interval & Draw Collection Status Filter Card
        val filterHeaderColor = MaterialTheme.colorScheme.primary
        val filterOnHeader = panelHeaderContentColor(filterHeaderColor)
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.7.dp, filterHeaderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(filterHeaderColor)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = filterOnHeader,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Filtros de Consulta",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = filterOnHeader
                        )
                    }
                    if (selectedDatePreset != SellerDrawDatePreset.ALL || selectedStatusFilter != CajaDrawStatusFilter.PENDING) {
                        Surface(
                            onClick = {
                                selectedDatePreset = SellerDrawDatePreset.ALL
                                selectedStatusFilter = CajaDrawStatusFilter.PENDING
                            },
                            color = filterOnHeader.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("seller_caja_clear_filters_btn")
                        ) {
                            Text(
                                text = "Ver Pendientes",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = filterOnHeader,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                // Date Interval Presets + Custom Range Pickers ("Todo" first so default active filter is immediately visible)
                val orderedDatePresets = remember {
                    listOf(
                        SellerDrawDatePreset.ALL,
                        SellerDrawDatePreset.TODAY,
                        SellerDrawDatePreset.DAYS_7,
                        SellerDrawDatePreset.DAYS_15,
                        SellerDrawDatePreset.DAYS_30,
                        SellerDrawDatePreset.CUSTOM
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Intervalo de Fecha:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(orderedDatePresets) { preset ->
                            FilterChip(
                                selected = selectedDatePreset == preset,
                                onClick = { selectedDatePreset = preset },
                                leadingIcon = if (preset == SellerDrawDatePreset.CUSTOM) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(preset.labelEs) },
                                modifier = Modifier.testTag("seller_caja_date_${preset.name.lowercase()}")
                            )
                        }
                    }

                    if (selectedDatePreset == SellerDrawDatePreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showStartDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_caja_date_from_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Fecha inicial",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Desde: ${dateFormatter.format(Date(customStartMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { showEndDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_caja_date_to_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Event,
                                    contentDescription = "Fecha final",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Hasta: ${dateFormatter.format(Date(customEndMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Draw Collection Status Filter (Pendiente por cobrar first -> auto-loaded on open)
                val orderedStatusFilters = remember {
                    listOf(
                        CajaDrawStatusFilter.PENDING,
                        CajaDrawStatusFilter.ALL,
                        CajaDrawStatusFilter.COLLECTED
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Estado de los Sorteos:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(orderedStatusFilters) { filter ->
                            val count = when (filter) {
                                CajaDrawStatusFilter.ALL -> dateScopedRows.size
                                CajaDrawStatusFilter.PENDING -> summary.pendingCount
                                CajaDrawStatusFilter.COLLECTED -> summary.collectedCount
                            }
                            FilterChip(
                                selected = selectedStatusFilter == filter,
                                onClick = { selectedStatusFilter = filter },
                                leadingIcon = when (filter) {
                                    CajaDrawStatusFilter.COLLECTED -> {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = if (selectedStatusFilter == filter) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    CajaDrawStatusFilter.PENDING -> {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = null,
                                                tint = if (selectedStatusFilter == filter) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    CajaDrawStatusFilter.ALL -> null
                                },
                                label = { Text("${filter.labelEs} ($count)") },
                                modifier = Modifier.testTag("seller_caja_status_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
                }
            }
        }

        // 4. Structured Draw List Header + Rows (Fecha | Sorteo | Num | Venta | Premio | Estado)
        if (filteredRows.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_caja_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (selectedStatusFilter == CajaDrawStatusFilter.PENDING) {
                            "Sin sorteos pendientes por cobrar"
                        } else {
                            "Sin sorteos para los filtros seleccionados"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (selectedStatusFilter == CajaDrawStatusFilter.PENDING) {
                            "No tienes dinero pendiente por ser retirado en este periodo. Puedes consultar sorteos ya cobrados cambiando el filtro a Todos o Cobrado."
                        } else {
                            "Ajusta el intervalo de fechas o cambia el estado entre Cobrado y Pendiente por cobrar para revisar el historial del puesto."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            val tableHeaderColor = MaterialTheme.colorScheme.primary
            val tableOnHeader = panelHeaderContentColor(tableHeaderColor)
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.8.dp, tableHeaderColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_caja_results_list")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Column Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tableHeaderColor)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            modifier = Modifier.weight(1.15f)
                        )
                        Text(
                            text = "Sorteo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            modifier = Modifier.weight(1.55f)
                        )
                        Text(
                            text = "Num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.75f)
                        )
                        Text(
                            text = "Venta",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Estado",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.25f)
                        )
                    }

                    filteredRows.forEachIndexed { idx, row ->
                        SellerCajaDrawListRow(
                            row = row,
                            isAlternate = idx % 2 == 1
                        )
                        if (idx < filteredRows.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }

    // Start Date Picker Dialog
    if (showStartDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customStartMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            customStartMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            selectedDatePreset = SellerDrawDatePreset.CUSTOM
                        }
                        showStartDatePicker = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    // End Date Picker Dialog
    if (showEndDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customEndMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            val localStart = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            customEndMillis = SellerFinishedDrawsEngine.endOfDayMillis(localStart, timeZone)
                            selectedDatePreset = SellerDrawDatePreset.CUSTOM
                        }
                        showEndDatePicker = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    // Dialog: Pending-Payout Tickets Belonging to Admin-Collected Draws
    if (showCollectedPendingDialog) {
        CollectedDrawsPendingTicketsDialog(
            boothName = myBooth?.name ?: "Puesto Asignado",
            tickets = pendingTicketsInCollectedDraws,
            totalPendingPrize = pendingInCollectedTotalPrize,
            onGoToWinners = {
                showCollectedPendingDialog = false
                onOpenWinners()
            },
            onDismiss = { showCollectedPendingDialog = false }
        )
    }

    // Dialog: Popup Registry of All Paid Collection Invoices Issued by the Administrator
    if (showPaidInvoicesDialog) {
        SellerPaidInvoicesRegistryDialog(
            boothName = myBooth?.name ?: "Puesto Asignado",
            invoices = sellerPaidOrPendingConfirmInvoices,
            timeZone = timeZone,
            onViewReport = { inv -> invoiceToReport = inv },
            onDismiss = { showPaidInvoicesDialog = false }
        )
    }

    // Dialog: Seller Pay Collection Invoice (with Discounts for Paid Reclaimed Prizes & Mandatory Commission Detail)
    invoiceToPay?.let { inv ->
        val eligiblePaidReclaimedForInvoice = remember(
            inv.id,
            inv.boothId,
            inv.boothCode,
            uiState.scopedReclaimedPendingPrizes,
            uiState.scopedTickets
        ) {
            val paidFolioUuids = uiState.scopedTickets
                .filter { !it.isVoided && (it.isPrizePaid || it.prizePayoutStatusEnum == PrizePayoutStatus.PAID) }
                .map { it.ticketFolioUuid }
                .toSet()
            val approvedPrizeIds = inv.sellerDiscountedReclaimedPrizeIdsCsv
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            uiState.scopedReclaimedPendingPrizes.filter { rec ->
                val sameBooth = rec.boothId == inv.boothId ||
                    (inv.boothCode.isNotBlank() && rec.boothCode.equals(inv.boothCode, ignoreCase = true))
                sameBooth &&
                    rec.id !in approvedPrizeIds &&
                    rec.statusEnum.eligibleForSellerDiscountAfterPayout &&
                    rec.ticketFolioUuid in paidFolioUuids
            }
        }
        val boothForInvoice = uiState.booths.firstOrNull { it.id == inv.boothId }
        SellerPayCollectionInvoiceDialog(
            invoice = inv,
            eligiblePaidReclaimedPrizes = eligiblePaidReclaimedForInvoice,
            payerCompType = uiState.currentUser?.compEnum ?: inv.sellerCompEnum,
            payerRole = uiState.currentUser?.roleEnum ?: UserRole.SELLER,
            existingDiscounts = uiState.scopedCollectionInvoiceDiscounts,
            boothMonthlyRent = boothForInvoice?.monthlyRentAmount ?: 0.0,
            boothMonthlyElectricity = boothForInvoice?.monthlyElectricityAmount ?: 0.0,
            serverNowMillis = uiState.serverClock.currentServerMillis(),
            timeZone = timeZone,
            onConfirmPay = { discountAmt, discountDetail, confirmedZero, discountedReclaimedIds, manualDiscountType, manualDiscounts ->
                viewModel.sellerPayCollectionInvoice(
                    invoiceId = inv.id,
                    sellerDiscountAmount = discountAmt,
                    sellerDiscountDetail = discountDetail,
                    confirmZeroNegativeReceipt = confirmedZero,
                    discountedReclaimedPrizeIds = discountedReclaimedIds,
                    sellerManualDiscountType = manualDiscountType,
                    sellerManualDiscounts = manualDiscounts
                )
                invoiceToPay = null
            },
            onSubmitDiscountForValidation = { newManualDiscounts, newReclaimedIds, manualDiscountType, discountDetail ->
                viewModel.sellerSubmitInvoiceDiscountForValidation(
                    invoiceId = inv.id,
                    newManualDiscounts = newManualDiscounts,
                    newDiscountedReclaimedPrizeIds = newReclaimedIds,
                    sellerManualDiscountType = manualDiscountType,
                    discountDetail = discountDetail
                )
                invoiceToPay = null
            },
            onDismiss = { invoiceToPay = null }
        )
    }

    // Dialog: Full Collection Invoice Report (Printable)
    invoiceToReport?.let { inv ->
        CollectionInvoiceReportDialog(
            invoice = inv,
            viewerRole = uiState.currentUser?.roleEnum ?: UserRole.SELLER,
            timeZone = timeZone,
            onPrintReport = { ctx, invoice -> viewModel.printCollectionInvoiceReport(ctx, invoice) },
            onDismiss = { invoiceToReport = null }
        )
    }

    prizeReturnToView?.let { retInv ->
        ReclaimedPrizeReturnInvoiceDetailDialog(
            invoice = retInv,
            timeZone = timeZone,
            canSellerConfirm = retInv.isPendingSellerConfirm,
            canAdminCancel = false,
            onPrintInvoice = { ctx, inv -> viewModel.printReclaimedPrizeReturnInvoice(ctx, inv) },
            onSellerConfirm = if (retInv.isPendingSellerConfirm) {
                {
                    prizeReturnToView = null
                    prizeReturnToConfirm = retInv
                }
            } else null,
            onDismiss = { prizeReturnToView = null }
        )
    }

    prizeReturnToConfirm?.let { retInv ->
        SellerConfirmPrizeReturnDialog(
            invoice = retInv,
            onConfirmReceipt = { note ->
                prizeReturnToConfirm = null
                viewModel.sellerConfirmReclaimedPrizeReturnInvoice(
                    returnInvoiceId = retInv.id,
                    confirmationNote = note,
                    onConfirmed = { confirmed -> prizeReturnToView = confirmed }
                )
            },
            onDismiss = { prizeReturnToConfirm = null }
        )
    }
}

@Composable
private fun SellerCajaSummaryPanel(
    summary: SellerCajaSummary,
    accounting: SellerCajaAccountingOverview,
    statusFilter: CajaDrawStatusFilter,
    collectedSettlement: CollectedDrawsSettlementSummary,
    sellerCompType: CompensationType,
    onOpenCollectedPendingTickets: () -> Unit = {}
) {
    val isPendingMode = statusFilter == CajaDrawStatusFilter.PENDING
    val isCollectedMode = statusFilter == CajaDrawStatusFilter.COLLECTED

    // Hero highlight strictly for "Total de dinero en mano por retirar":
    // Negative -> Solid Red; Positive -> Solid Green; Zero -> Neutral surfaceVariant
    val heroNegative = accounting.isNegative
    val heroPositive = accounting.isPositive
    val heroBg = when {
        heroNegative -> RiskRed
        heroPositive -> RiskGreen
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val heroBorder = when {
        heroNegative -> RiskRed
        heroPositive -> RiskGreen
        else -> MaterialTheme.colorScheme.outline
    }
    val heroFg = when {
        heroNegative || heroPositive -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val heroSubFg = when {
        heroNegative || heroPositive -> Color.White.copy(alpha = 0.90f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val summaryHeaderColor = MaterialTheme.colorScheme.primary
    val summaryOnHeader = panelHeaderContentColor(summaryHeaderColor)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.8.dp, summaryHeaderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_caja_summary_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Colored top header band separating header from summary body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(summaryHeaderColor)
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
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Resumen contable de Caja",
                        tint = summaryOnHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Resumen Contable de Caja",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = summaryOnHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = summaryOnHeader.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${accounting.uncollectedDrawsCount} no cobr.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = summaryOnHeader,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // HERO PANEL: El total de dinero en mano por retirar (Red if negative, Green if positive)
                Surface(
                    color = heroBg,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(2.dp, heroBorder),
                    shadowElevation = if (heroNegative || heroPositive) 3.dp else 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_caja_en_mano_box")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            heroNegative -> Icons.Default.TrendingDown
                                            heroPositive -> Icons.Default.TrendingUp
                                            else -> Icons.Default.Balance
                                        },
                                        contentDescription = "Dinero en mano por retirar",
                                        tint = heroFg,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Total Dinero en Mano por Retirar",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = heroFg
                                    )
                                }
                                Text(
                                    text = when {
                                        heroNegative -> "Saldo negativo: requiere efectivo del Administrador para premios y comisión"
                                        heroPositive -> "Saldo positivo: efectivo disponible en mano para retiro del Administrador"
                                        else -> "Balance equilibrado en sorteos no cobrados (C$ 0)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = heroSubFg
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            val cajaText = formatSignedCordobas(accounting.cashInHandToWithdraw)
                            var cajaFontSize by remember(cajaText) {
                                mutableStateOf(
                                    when {
                                        cajaText.length <= 11 -> 20.sp
                                        cajaText.length <= 14 -> 17.sp
                                        else -> 14.sp
                                    }
                                )
                            }
                            Text(
                                text = cajaText,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = cajaFontSize
                                ),
                                color = heroFg,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                onTextLayout = { res ->
                                    if ((res.didOverflowWidth || res.hasVisualOverflow) && cajaFontSize.value > 11f) {
                                        cajaFontSize = (cajaFontSize.value - 1f).coerceAtLeast(11f).sp
                                    }
                                },
                                modifier = Modifier.testTag("seller_caja_en_mano_value")
                            )
                        }

                        // Transparent Formula Strip inside Hero Panel
                        Surface(
                            color = if (heroNegative || heroPositive) Color.Black.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val formulaDetail = buildString {
                                append("Ventas No Cobr. ${formatMoney(accounting.uncollectedTotalSales)}")
                                append(" − Premios ${formatMoney(accounting.uncollectedTotalPrizes)}")
                                append(" − Comisión ${formatMoney(accounting.uncollectedSalesCommission)}")
                                if (accounting.hasRotatorAdjustment) {
                                    append(" − Rotador ${formatMoney(accounting.uncollectedRotatorNetMovement)}")
                                }
                            }
                            Text(
                                text = formulaDetail,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = heroFg,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // 2x2 ACCOUNTING BREAKDOWN GRID (Requested 4 Totals)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CajaAccountingMetricTile(
                        title = "Premios Sorteos No Cobrados",
                        value = formatMoney(accounting.uncollectedTotalPrizes),
                        subtitle = "${accounting.uncollectedDrawsCount} sorteo(s) no cobr.",
                        icon = Icons.Default.EmojiEvents,
                        accentColor = BurnishedGold,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("seller_caja_uncollected_prizes_total")
                    )
                    CajaAccountingMetricTile(
                        title = "Premios Pagados (No Cobrados)",
                        value = formatMoney(accounting.uncollectedPaidPrizes),
                        subtitle = "Pagados al cliente",
                        icon = Icons.Default.Verified,
                        accentColor = RiskGreen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("seller_caja_uncollected_paid_prizes_total")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CajaAccountingMetricTile(
                        title = "Tickets No Pagados (Cobrados)",
                        value = formatMoney(accounting.unpaidTicketsInCollectedDrawsAmount),
                        subtitle = "${accounting.unpaidTicketsInCollectedDrawsCount} ticket(s) pend.",
                        icon = Icons.Default.PendingActions,
                        accentColor = if (accounting.unpaidTicketsInCollectedDrawsCount > 0) RiskAmber else ImperialTeal,
                        onClick = onOpenCollectedPendingTickets,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("seller_caja_unpaid_collected_tickets_total")
                    )
                    val commSubtitle = if (accounting.sellerCompensationType == CompensationType.PERCENTAGE) {
                        "${"%.1f".format(Locale.US, accounting.sellerCommissionPct)}% s/ ventas no cobr."
                    } else {
                        "Esquema Salario Fijo"
                    }
                    CajaAccountingMetricTile(
                        title = "Comisión Venta (No Cobrados)",
                        value = formatMoney(accounting.uncollectedSalesCommission),
                        subtitle = commSubtitle,
                        icon = Icons.Default.Percent,
                        accentColor = ImperialTeal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("seller_caja_uncollected_commission_total")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                // Filtered Query Strip: Sorteos | Suma Ventas | Suma Premios
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CajaMiniMetricBox(
                        label = "Sorteos (${statusFilter.labelEs})",
                        value = "${summary.totalDraws}",
                        sublabel = when {
                            isPendingMode -> "Por cobrar"
                            isCollectedMode -> "Cobrados"
                            else -> "Consultados"
                        },
                        valueColor = when {
                            isPendingMode && summary.totalDraws > 0 -> RiskAmber
                            isCollectedMode && summary.totalDraws > 0 -> RiskGreen
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("seller_caja_total_draws")
                    )
                    CajaMiniMetricBox(
                        label = "Suma Ventas",
                        value = formatMoney(summary.totalSales),
                        sublabel = "Filtro activo",
                        valueColor = ImperialTeal,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("seller_caja_total_sales")
                    )
                    CajaMiniMetricBox(
                        label = "Suma Premios",
                        value = formatMoney(summary.totalPrizes),
                        sublabel = "Filtro activo",
                        valueColor = BurnishedGold,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("seller_caja_total_prizes")
                    )
                }

                if (summary.hasRotatorMovement) {
                    val rotSignedText = if (summary.rotatorNetMovement >= 0.0) {
                        "-${formatMoney(summary.rotatorNetMovement)}"
                    } else {
                        "+${formatMoney(kotlin.math.abs(summary.rotatorNetMovement))}"
                    }
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.52f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller_caja_rotator_deduction_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "Descuento Movimiento Rotador",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = "Vta Rotador: ${formatMoney(summary.rotatorSales)} • Prm Pag. Rotador: ${formatMoney(summary.rotatorPrizesPaid)} (Vta Propia: ${formatMoney(summary.sellerOwnSales)})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = DeepInkText.copy(alpha = 0.82f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = rotSignedText,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskRed
                            )
                        }
                    }
                }

            // Collected Draws Settlement Breakdown (only when querying Cobrado):
            // - Cash delivered to Administrator OR left by Administrator to Seller (or both if mixed)
            // - Seller pay/commission generated
            // - Total discounts applied
            if (isCollectedMode) {
                val hasDeliveredToAdmin = collectedSettlement.deliveredToAdminAmount > 0.005
                val hasLeftByAdmin = collectedSettlement.leftByAdminToSellerAmount > 0.005

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seller_caja_collected_settlement_breakdown"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasDeliveredToAdmin && hasLeftByAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CollectedSettlementTile(
                                title = "Entregado al Admin",
                                value = formatMoney(collectedSettlement.deliveredToAdminAmount),
                                subtitle = "Dinero entregado",
                                icon = Icons.Default.ArrowUpward,
                                accentColor = RiskGreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("seller_caja_delivered_to_admin")
                            )
                            CollectedSettlementTile(
                                title = "Dejado por el Admin",
                                value = formatMoney(collectedSettlement.leftByAdminToSellerAmount),
                                subtitle = "Aporte recibido",
                                icon = Icons.Default.ArrowDownward,
                                accentColor = InfoBlue,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("seller_caja_left_by_admin")
                            )
                        }
                    } else if (hasLeftByAdmin) {
                        CollectedSettlementTile(
                            title = "Dinero dejado por el Administrador",
                            value = formatMoney(collectedSettlement.leftByAdminToSellerAmount),
                            subtitle = "Efectivo que el administrador dejó al vendedor para saldar factura",
                            icon = Icons.Default.ArrowDownward,
                            accentColor = InfoBlue,
                            horizontalBanner = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_caja_left_by_admin")
                        )
                    } else {
                        CollectedSettlementTile(
                            title = "Dinero entregado al Administrador",
                            value = formatMoney(collectedSettlement.deliveredToAdminAmount),
                            subtitle = if (hasDeliveredToAdmin) {
                                "Efectivo entregado al administrador por estos sorteos"
                            } else {
                                "Sin entrega de efectivo registrada en estos sorteos"
                            },
                            icon = Icons.Default.ArrowUpward,
                            accentColor = ImperialTeal,
                            horizontalBanner = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_caja_delivered_to_admin")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CollectedSettlementTile(
                            title = "Pago del Vendedor",
                            value = formatMoney(collectedSettlement.sellerPayGeneratedAmount),
                            subtitle = if (sellerCompType == CompensationType.PERCENTAGE) {
                                "Comisión generada"
                            } else {
                                "Régimen salario fijo"
                            },
                            icon = Icons.Default.Payments,
                            accentColor = RiskGreen,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("seller_caja_seller_pay_generated")
                        )
                        CollectedSettlementTile(
                            title = "Descuento Total",
                            value = formatMoney(collectedSettlement.totalSellerDiscountAmount),
                            subtitle = "Alquiler y gastos",
                            icon = Icons.Default.Receipt,
                            accentColor = RiskRed,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("seller_caja_total_discounts")
                        )
                    }

                    if (collectedSettlement.matchedInvoiceCount > 0) {
                        Text(
                            text = "Liquidación consolidada de ${collectedSettlement.matchedInvoiceCount} ${if (collectedSettlement.matchedInvoiceCount == 1) "factura cobrada" else "facturas cobradas"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun CajaAccountingMetricTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var valueFontSize by remember(value) {
        mutableStateOf(
            when {
                value.length <= 10 -> 15.5.sp
                value.length <= 13 -> 13.5.sp
                value.length <= 15 -> 12.sp
                else -> 10.5.sp
            }
        )
    }

    val tileShape = RoundedCornerShape(10.dp)
    val tileColor = accentColor.copy(alpha = 0.09f)
    val tileBorder = BorderStroke(1.1.dp, accentColor.copy(alpha = 0.45f))

    val tileContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = valueFontSize
                ),
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                onTextLayout = { res ->
                    if ((res.didOverflowWidth || res.hasVisualOverflow) && valueFontSize.value > 9.5f) {
                        valueFontSize = (valueFontSize.value - 0.8f).coerceAtLeast(9.5f).sp
                    }
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Ver detalle",
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = tileColor,
            shape = tileShape,
            border = tileBorder,
            modifier = modifier
        ) {
            tileContent()
        }
    } else {
        Surface(
            color = tileColor,
            shape = tileShape,
            border = tileBorder,
            modifier = modifier
        ) {
            tileContent()
        }
    }
}

@Composable
private fun CollectedSettlementTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    horizontalBanner: Boolean = false,
    modifier: Modifier = Modifier
) {
    var valueFontSize by remember(value, horizontalBanner) {
        mutableStateOf(
            if (horizontalBanner) {
                when {
                    value.length <= 11 -> 17.sp
                    value.length <= 14 -> 15.sp
                    else -> 13.sp
                }
            } else {
                when {
                    value.length <= 9 -> 15.sp
                    value.length <= 12 -> 13.5.sp
                    value.length <= 14 -> 12.sp
                    else -> 10.5.sp
                }
            }
        )
    }

    Surface(
        color = accentColor.copy(alpha = 0.09f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        if (horizontalBanner) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = valueFontSize
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { res ->
                        if ((res.didOverflowWidth || res.hasVisualOverflow) && valueFontSize.value > 10f) {
                            valueFontSize = (valueFontSize.value - 0.8f).coerceAtLeast(10f).sp
                        }
                    }
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = valueFontSize
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { res ->
                        if ((res.didOverflowWidth || res.hasVisualOverflow) && valueFontSize.value > 9.5f) {
                            valueFontSize = (valueFontSize.value - 0.8f).coerceAtLeast(9.5f).sp
                        }
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CajaMiniMetricBox(
    label: String,
    value: String,
    sublabel: String = "",
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    var valueFontSize by remember(value) {
        mutableStateOf(
            when {
                value.length <= 8 -> 14.sp
                value.length <= 11 -> 12.5.sp
                value.length <= 14 -> 11.sp
                else -> 10.sp
            }
        )
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = valueFontSize
                ),
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                onTextLayout = { res ->
                    if ((res.didOverflowWidth || res.hasVisualOverflow) && valueFontSize.value > 9f) {
                        valueFontSize = (valueFontSize.value - 0.8f).coerceAtLeast(9f).sp
                    }
                }
            )
            if (sublabel.isNotBlank()) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SellerCajaDrawListRow(
    row: BoothCajaDrawRow,
    isAlternate: Boolean
) {
    val isCollected = row.collectionStatus == CajaDrawCollectionStatus.COLLECTED
    val statusBg = if (isCollected) RiskGreenContainer else RiskAmberContainer
    val statusTextColor = if (isCollected) RiskGreen else DeepInkText

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isAlternate) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                else MaterialTheme.colorScheme.surface
            )
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("seller_caja_row_${row.rowKey}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Fecha
            Text(
                text = row.shortDisplayDate,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1.15f)
            )
            // Sorteo
            Row(
                modifier = Modifier.weight(1.55f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(row.drawColorHex))
                )
                Text(
                    text = row.drawName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Num (Número ganador)
            Box(
                modifier = Modifier.weight(0.75f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = if (row.winningNumber != null) Color(row.drawColorHex) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = row.winningNumber ?: "--",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (row.winningNumber != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            // Venta
            Text(
                text = formatMoney(row.totalSales),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.25f)
            )
            // Premio
            Text(
                text = formatMoney(row.totalPrize),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = if (row.totalPrize > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.25f)
            )
            // Estado
            Box(
                modifier = Modifier.weight(1.25f),
                contentAlignment = Alignment.CenterEnd
            ) {
                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = row.collectionStatus.shortLabelEs,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = statusTextColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (row.operatorSummaries.size > 1) {
            Text(
                text = "Operadores del puesto: ${row.operatorSummaries.joinToString(" + ")}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (row.hasRotatorActivity) {
            val rotLabel = row.rotatorNames.joinToString(", ").ifBlank { "Rotador" }
            val rotStatusSuffix = if (row.rotatorCollectedByAdmin) " • Cobrado Admin" else ""
            val dedStr = if (row.rotatorNetMovement >= 0.0) {
                "-${formatMoney(row.rotatorNetMovement)}"
            } else {
                "+${formatMoney(kotlin.math.abs(row.rotatorNetMovement))}"
            }
            Text(
                text = "Desc. Rotador ($rotLabel$rotStatusSuffix): $dedStr (Vta ${formatMoney(row.rotatorSales)} / PrmPag ${formatMoney(row.rotatorPrizesPaid)})",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = BurnishedGold,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CollectedDrawsPendingTicketsDialog(
    boothName: String,
    tickets: List<PendingPayoutInCollectedDrawTicket>,
    totalPendingPrize: Double,
    onGoToWinners: () -> Unit,
    onDismiss: () -> Unit
) {
    val headerColor = MaterialTheme.colorScheme.primary
    val onHeader = panelHeaderContentColor(headerColor)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.8.dp, headerColor),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 640.dp)
                .heightIn(max = 620.dp)
                .testTag("seller_caja_collected_pending_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Colored Header Bar matching Premios Pendientes popup
                Surface(
                    color = headerColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = onHeader,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Boletos Pendientes por Pagar",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = onHeader,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$boothName • Sorteos cobrados por el Administrador",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = onHeader.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_seller_caja_collected_pending_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar listado",
                                tint = onHeader
                            )
                        }
                    }
                }

                // Summary Strip
                Surface(
                    color = if (tickets.isNotEmpty()) RiskAmberContainer.copy(alpha = 0.65f) else RiskGreenContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (tickets.size == 1) {
                                "1 boleto pendiente por pagar"
                            } else {
                                "${tickets.size} boletos pendientes por pagar"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText
                        )
                        Text(
                            text = "Total: ${formatMoney(totalPendingPrize)}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (tickets.isNotEmpty()) RiskRed else RiskGreen
                        )
                    }
                }

                if (tickets.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = RiskGreen,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Sin boletos pendientes por pagar",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "No hay boletos ganadores pendientes por pagar en sorteos cobrados por el Administrador para este puesto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    // Tabular Header: ID Tickets | Fecha | Turno | Num | Premio
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ID Tickets",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.05f)
                        )
                        Text(
                            text = "Turno",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.20f)
                        )
                        Text(
                            text = "Num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.60f)
                        )
                        Text(
                            text = "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .testTag("seller_caja_collected_pending_table_list")
                    ) {
                        itemsIndexed(
                            items = tickets,
                            key = { _, item -> "caja_pend_${item.folioUuid}" }
                        ) { index, item ->
                            val rowBg = if (index % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                                    .testTag("seller_caja_collected_pending_ticket_${item.shortFolio}"),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // ID Tickets
                                    Text(
                                        text = item.shortFolio,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                    // Fecha
                                    Text(
                                        text = item.drawDateDisplay,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.05f)
                                    )
                                    // Turno
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1.20f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(item.drawColorHex))
                                        )
                                        Text(
                                            text = item.drawName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // Num
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.weight(0.60f)
                                    ) {
                                        Surface(
                                            color = Color(item.drawColorHex),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = item.winningNumber,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.sp
                                                ),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    // Premio
                                    Text(
                                        text = formatMoney(item.prizeAmount),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 11.sp
                                        ),
                                        color = RiskAmber,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.15f)
                                    )
                                }

                                if (item.isPrizeReclaimedByAdmin) {
                                    val custodyEnum = ReclaimedPrizeCustodyStatus.entries.firstOrNull {
                                        it.name == item.prizeReclaimedStatus
                                    }
                                    val statusLabel = when (custodyEnum) {
                                        ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN, null -> "Retenido por el Administrador"
                                        ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT -> "En Factura Pendiente"
                                        else -> custodyEnum.labelEs
                                    }
                                    Text(
                                        text = "$statusLabel (${item.prizeReclaimedByAdminName.ifBlank { "Admin" }}) • Vendedor sin este efectivo",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = RiskRed,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }

                // Footer Bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tickets.isNotEmpty()) {
                            Button(
                                onClick = onGoToWinners,
                                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_caja_go_to_winners_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Ir a Ganadores", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = headerColor, contentColor = onHeader),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("close_seller_caja_collected_pending_btn")
                        ) {
                            Text("Cerrar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SellerPaidInvoicesRegistryDialog(
    boothName: String,
    invoices: List<CollectionInvoiceEntity>,
    timeZone: TimeZone,
    onViewReport: (CollectionInvoiceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    val dateTimeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val pendingConfirmCount = remember(invoices) {
        invoices.count { it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM }
    }
    val confirmedCount = invoices.size - pendingConfirmCount
    val filteredInvoices = remember(invoices, statusFilter) {
        when (statusFilter) {
            "PENDING_CONFIRM" -> invoices.filter {
                it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM
            }
            "CONFIRMED" -> invoices.filter {
                it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED ||
                    it.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY
            }
            else -> invoices
        }
    }
    val totalFilteredPaid = remember(filteredInvoices) {
        filteredInvoices.sumOf { it.finalPayableAmount }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("seller_paid_invoices_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = ImperialTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Facturas Pagadas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "$boothName • Emitidas por el Administrador",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Summary Bar
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filteredInvoices.size} factura(s)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText
                        )
                        Text(
                            text = formatMoney(totalFilteredPaid),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = ImperialTeal
                        )
                    }
                }

                // Quick Status Filters
                if (invoices.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = statusFilter == "ALL",
                                onClick = { statusFilter = "ALL" },
                                label = { Text("Todas (${invoices.size})") },
                                modifier = Modifier.testTag("seller_paid_dialog_filter_all")
                            )
                        }
                        item {
                            FilterChip(
                                selected = statusFilter == "PENDING_CONFIRM",
                                onClick = { statusFilter = "PENDING_CONFIRM" },
                                label = { Text("Por Confirmar ($pendingConfirmCount)") },
                                modifier = Modifier.testTag("seller_paid_dialog_filter_pending_confirm")
                            )
                        }
                        item {
                            FilterChip(
                                selected = statusFilter == "CONFIRMED",
                                onClick = { statusFilter = "CONFIRMED" },
                                label = { Text("Pago Recibido ($confirmedCount)") },
                                modifier = Modifier.testTag("seller_paid_dialog_filter_confirmed")
                            )
                        }
                    }
                }

                if (filteredInvoices.isEmpty()) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Receipt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No hay facturas pagadas en esta vista.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    filteredInvoices.forEach { paidInv ->
                        val isConfirmed = paidInv.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED ||
                            paidInv.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY
                        val badgeColor = if (isConfirmed) RiskGreen else InfoBlue
                        val timestampMillis = paidInv.sellerPaidAt ?: paidInv.createdAt

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_paid_invoice_row_${paidInv.id}")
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
                                            text = "${paidInv.invoiceFolio} • ${paidInv.pendingDrawsCount} sorteo(s)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Admin: ${paidInv.adminName} • ${dateTimeFmt.format(Date(timestampMillis))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        color = badgeColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = paidInv.statusEnum.sellerLabelEs,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Venta: ${formatMoney(paidInv.totalSales)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Text(
                                        text = "Premio: -${formatMoney(paidInv.totalPrizes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskRed
                                    )
                                }

                                if (paidInv.sellerCommissionAmount > 0.0) {
                                    Text(
                                        text = "Comisión descontada (${"%.1f".format(paidInv.sellerCommissionPct)}%): -${formatMoney(paidInv.sellerCommissionAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGold,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (paidInv.sellerDiscountAmount > 0.0) {
                                    Text(
                                        text = "Descuento: -${formatMoney(paidInv.sellerDiscountAmount)}${if (paidInv.sellerDiscountDetail.isNotBlank()) " (${paidInv.sellerDiscountDetail})" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskRed,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (paidInv.isNegativeBalance) {
                                    Text(
                                        text = "Saldo negativo cubierto por Admin: +${formatMoney(paidInv.adminNegativeCoverAmount)} (Factura en C$ 0)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Total Factura",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = formatMoney(paidInv.finalPayableAmount),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = if (isConfirmed) RiskGreen else InfoBlue
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onViewReport(paidInv) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("seller_paid_invoice_report_btn_${paidInv.id}")
                                    ) {
                                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Ver Reporte", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("seller_paid_invoices_dialog_close_btn")
            ) {
                Text("Cerrar")
            }
        }
    )
}

