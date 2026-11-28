package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun LazyListScope.cordobasCashReconciliationItem(
    uiState: MainUiState
) {
    val validTickets = uiState.scopedTickets.filter { !it.isVoided }
    val cashSales = validTickets.filter { it.paymentEnum == PaymentMethod.CASH }.sumOf { it.amount }
    val digitalSales = validTickets.filter { it.paymentEnum != PaymentMethod.CASH }.sumOf { it.amount }
    val totalCordobas = cashSales + digitalSales
    val prizeEval = SellerWinnersSearchEngine.evaluateFinancePrizes(
        tickets = validTickets,
        draws = uiState.scopedDraws,
        dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
        finishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
        serverNowMillis = uiState.serverClock.currentServerMillis(),
        timeZone = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    )
    val netRealAfterPaidPrizes = totalCordobas - prizeEval.paidPrizeTotal
    val netProjectedAfterAllPrizes = totalCordobas - prizeEval.declaredPrizeTotal

    item {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("finance_cash_reconciliation_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Payments, contentDescription = null, tint = ImperialTeal)
                        Text("Conciliación de Caja Oficial (Córdobas C$)", style = MaterialTheme.typography.titleSmall)
                    }
                    Surface(color = RiskGreenContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "SOLO C$ (NIO)",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Efectivo: ${formatMoney(cashSales)}", style = MaterialTheme.typography.bodySmall)
                    Text("Digital/Tarjeta: ${formatMoney(digitalSales)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "Ingresos Brutos Consolidados: ${formatMoney(totalCordobas)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = ImperialTeal
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    text = "Evaluación Financiera de Premios Ganadores",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("finance_prizes_evaluation_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Premios Pagados", style = MaterialTheme.typography.labelSmall, color = DeepInkText)
                            Text(
                                text = "-${formatMoney(prizeEval.paidPrizeTotal)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskGreen
                            )
                            Text(
                                text = "${prizeEval.paidTicketsCount} boleto${if (prizeEval.paidTicketsCount == 1) "" else "s"} pagado${if (prizeEval.paidTicketsCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.8f)
                            )
                        }
                    }
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Pendientes por Pagar", style = MaterialTheme.typography.labelSmall, color = DeepInkText)
                            Text(
                                text = formatMoney(prizeEval.pendingPrizeTotal),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskAmber
                            )
                            Text(
                                text = "${prizeEval.pendingTicketsCount} boleto${if (prizeEval.pendingTicketsCount == 1) "" else "s"} pendiente${if (prizeEval.pendingTicketsCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Balance Neto Real (Ventas - Pagados):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatMoney(netRealAfterPaidPrizes),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (netRealAfterPaidPrizes >= 0.0) RiskGreen else RiskRed
                    )
                }
                if (prizeEval.pendingPrizeTotal > 0.0) {
                    val custodiedInCaja = uiState.scopedHandovers
                        .filter { it.typeEnum == HandoverType.ADMIN_TO_CASHIER && it.statusEnum != ApprovalStatus.REJECTED }
                        .sumOf { it.pendingPrizesAmount.coerceAtLeast(0.0) }
                    val pendingInBooths = (prizeEval.pendingPrizeTotal - custodiedInCaja).coerceAtLeast(0.0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Premios Pend. en Custodia en Caja:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${formatMoney(custodiedInCaja)} (En puestos: ${formatMoney(pendingInBooths)})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (pendingInBooths > 0.01) RiskAmber else RiskGreen
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Proyección Neta (tras pagar pendientes):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(netProjectedAfterAllPrizes),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (netProjectedAfterAllPrizes >= 0.0) ImperialTeal else RiskRed
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dedicated norm enforcement card showing unpaid ("Pendiente de Pago") prizes that the
 * Administrator must require from booths and deliver to Caja together with booth cash collections.
 */
fun LazyListScope.pendingPrizesHandoverCardItem(
    summary: com.example.data.repository.AdminPendingPrizeHandoverSummary,
    actorRole: UserRole,
    onDeliverToCajaClick: () -> Unit
) {
    val hasRemaining = summary.remainingPendingPrizesToDeliver > 0.01
    val hasAnyPending = summary.totalPendingPrizeAmount > 0.01
    if (!hasAnyPending && actorRole != UserRole.ADMINISTRATOR) return

    item(key = "pending_prizes_handover_card") {
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = if (hasRemaining) {
                    BurnishedGoldContainer.copy(alpha = 0.65f)
                } else {
                    RiskGreenContainer.copy(alpha = 0.55f)
                }
            ),
            border = BorderStroke(
                width = 1.5.dp,
                color = if (hasRemaining) BurnishedGold else RiskGreen.copy(alpha = 0.65f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("finance_pending_prizes_handover_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (hasRemaining) Icons.Default.AccountBalanceWallet else Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = if (hasRemaining) MidnightNavy else RiskGreen
                        )
                        Column {
                            Text(
                                text = "Premios Pendientes de Pago → Entrega a Caja",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            Text(
                                text = if (hasRemaining) {
                                    "Requerido por Administrador junto con Recaudación en puestos"
                                } else if (hasAnyPending) {
                                    "Total de premios pendientes ya respaldado en entregas a Caja"
                                } else {
                                    "Sin premios pendientes de pago en tus puestos"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Surface(
                        color = if (hasRemaining) MidnightNavy else RiskGreen,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (hasRemaining) "REQUERIDO" else "AL DÍA",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasRemaining) BurnishedGoldLight else Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Por Requerir y Entregar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatMoney(summary.remainingPendingPrizesToDeliver),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (hasRemaining) RiskAmber else RiskGreen,
                                modifier = Modifier.testTag("pending_prizes_remaining_to_caja_value")
                            )
                            Text(
                                text = "${summary.totalPendingTicketsCount} boleto(s) sin pagar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("En Custodia Caja", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatMoney(summary.alreadyDeliveredToCajaAmount),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = ImperialTeal
                            )
                            Text(
                                text = "Total pend.: ${formatMoney(summary.totalPendingPrizeAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val boothsWithPending = summary.boothBreakdown.filter { it.pendingPrizeTotal > 0.0 }
                if (boothsWithPending.isNotEmpty()) {
                    HorizontalDivider(color = DeepInkText.copy(alpha = 0.15f))
                    Text(
                        text = "Desglose por puesto (premios sin pagar):",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = DeepInkText
                    )
                    boothsWithPending.take(6).forEach { bp ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "• ${bp.boothName} (${bp.pendingTicketsCount} bol. pend.)",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepInkText,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatMoney(bp.pendingPrizeTotal),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = MidnightNavy
                            )
                        }
                    }
                }

                Text(
                    text = "Normativa: Si existen premios no pagados, el Administrador requiere el total de dinero de premios Pendientes de Pago y lo entrega a Caja junto con la Recaudación de Dinero en los puestos.",
                    style = MaterialTheme.typography.labelSmall,
                    color = DeepInkText.copy(alpha = 0.88f)
                )

                if (hasRemaining && (actorRole == UserRole.ADMINISTRATOR || actorRole.isExecutive)) {
                    Button(
                        onClick = onDeliverToCajaClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MidnightNavy,
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.2.dp, BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_handover_with_pending_prizes_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = BurnishedGoldLight,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Entregar Recaudación + Premios Pendientes a Caja",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

fun LazyListScope.cashThresholdAlertsItems(uiState: MainUiState) {
    val admins = uiState.scopedUsers.filter { it.roleEnum == UserRole.ADMINISTRATOR }
    val breached = admins.mapNotNull { admin ->
        val boothIds = uiState.scopedBooths.filter { it.adminId == admin.id }.map { it.id }.toSet()
        val heldCash = uiState.scopedTickets
            .filter { !it.isVoided && it.boothId in boothIds && it.paymentEnum == PaymentMethod.CASH && it.shiftStateEnum != ShiftAccountingState.SETTLED }
            .sumOf { it.amount }
        if (heldCash >= admin.cashHoldingLimit) Triple(admin, heldCash, admin.cashHoldingLimit) else null
    }

    if (breached.isNotEmpty()) {
        items(breached, key = { it.first.id }) { (admin, held, limit) ->
            Surface(
                color = RiskRedContainer,
                border = BorderStroke(1.dp, RiskRed),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.NotificationImportant, contentDescription = null, tint = RiskRed)
                    Text(
                        "ALERTA UMBRAL EFECTIVO: ${admin.fullName} retiene ${formatMoney(held)} (límite ${formatMoney(limit)}). Requerida entrega inmediata a Caja.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = DeepInkText
                    )
                }
            }
        }
    }
}

fun LazyListScope.cashierExpensesAndSuppliesItems(
    uiState: MainUiState,
    onOpenExpenseDialog: () -> Unit,
    onOpenSupplyDialog: () -> Unit
) {
    // 1. Direct Cashier Supply Purchases & Utility Payments
    val pendingDeductTotal = uiState.scopedCashierExpenses.filter { !it.deductedInHandover }.sumOf { it.amount }

    item {
        SectionHeader(
            title = "Compras de Suministros y Pago de Servicios",
            subtitle = "Se deducen automáticamente en entregas de Caja a Gerencia/Dueño (Pendiente: ${formatMoney(pendingDeductTotal)})",
            action = {
                Button(onClick = onOpenExpenseDialog, modifier = Modifier.testTag("open_cashier_expense_btn")) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Registrar")
                }
            }
        )
    }

    if (uiState.scopedCashierExpenses.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Sin compras de suministros ni pagos de servicios registrados aún.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(uiState.scopedCashierExpenses, key = { it.id }) { exp ->
            val ts = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(exp.createdAt))
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${if (exp.category == "SUPPLY") "Insumo" else "Servicio"}: ${exp.description}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Ref: ${exp.invoiceRef} • ${exp.cashierName} • $ts • ${if (exp.deductedInHandover) "Deducido" else "Pend. Deducción"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "-${formatMoney(exp.amount)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = RiskRed
                    )
                }
            }
        }
    }

    // 2. Thermal Paper Roll Consumption Analysis (58mm/80mm) & Booth Supplies Inventory
    item {
        Spacer(Modifier.height(6.dp))
        SectionHeader(
            title = "Consumo de Papel Térmico (58/80mm) e Inventario",
            subtitle = "Auditoría de consumo teórico por boletos emitidos vs. rollos asignados por puesto",
            action = {
                FilledTonalButton(onClick = onOpenSupplyDialog, modifier = Modifier.testTag("open_supply_inv_btn")) {
                    Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Insumo")
                }
            }
        )
    }

    // Theoretical Thermal Paper Consumption per Booth
    val printedTickets = uiState.scopedTickets.filter { !it.isVoided && it.physicalPrinted }
    val foliosByBooth = printedTickets.groupBy { it.boothId }

    item {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Análisis de Consumo Teórico de Rollos Térmicos", style = MaterialTheme.typography.titleSmall)
                if (uiState.scopedBooths.isEmpty()) {
                    Text(
                        "Boletos impresos globales: ${printedTickets.map { it.ticketFolioUuid }.distinct().size} (≈ ${"%.2f".format(printedTickets.size * 0.008)} rollos de 58mm).",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    uiState.scopedBooths.forEach { b ->
                        val lines = foliosByBooth[b.id].orEmpty()
                        val uniqueReceipts = lines.map { it.ticketFolioUuid }.distinct().size
                        // Approx 12cm base + 1.5cm per line on 30m roll
                        val expectedRolls = ((uniqueReceipts * 0.12) + (lines.size * 0.015)) / 30.0
                        val assignedRolls = uiState.scopedSupplies
                            .filter { it.boothId == b.id && it.category.startsWith("PAPER") }
                            .sumOf { it.assignedRollsQty }
                        val discrepancy = assignedRolls - expectedRolls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.name, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "$uniqueReceipts boletos impresos • Teórico: ${"%.2f".format(expectedRolls)} rollos • Asignados: $assignedRolls",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (assignedRolls > 0 && discrepancy > 2.0) {
                                Surface(color = RiskAmberContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        "Revisar Merma",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.scopedSupplies.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Agregue rollos térmicos (58mm/80mm), terminales o impresoras para monitorear stock y alertas de reposición.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(uiState.scopedSupplies, key = { it.id }) { sup ->
            val lowStock = sup.stockQty <= sup.lowStockThreshold
            OutlinedCard(
                border = BorderStroke(1.dp, if (lowStock) RiskRed else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${sup.itemName} (${sup.category})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${sup.boothName} • Stock: ${sup.stockQty} • Rollos Asignados: ${sup.assignedRollsQty}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = if (lowStock) RiskRed else RiskGreenContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            if (lowStock) "STOCK BAJO" else "OK",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (lowStock) Color.White else RiskGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
