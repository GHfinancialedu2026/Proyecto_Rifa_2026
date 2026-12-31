package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.BoothCollectionOverview
import com.example.data.repository.CollectionInvoiceEngine
import com.example.data.repository.CommissionLoanDeductionPlan
import com.example.data.repository.HrLoanEngine
import com.example.data.repository.PendingPayoutInCollectedDrawTicket
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Modal shown to the Administrator when generating a new collection invoice for a booth.
 * Automatically displays mandatory % commission deduction and, if balance is negative,
 * provides the input to enter the cash cover amount so the invoice closes at C$ 0.00.
 */
@Composable
fun AdminGenerateCollectionInvoiceDialog(
    overview: BoothCollectionOverview,
    existingReclaimedPrizes: List<ReclaimedPendingPrizeEntity> = emptyList(),
    isCommissionAdmin: Boolean = false,
    adminOperationalExpensePct: Double = 0.0,
    internalLoans: List<InternalLoanEntity> = emptyList(),
    loanFundMovements: List<HrLoanFundMovementEntity> = emptyList(),
    payrollReceipts: List<PayrollReceiptEntity> = emptyList(),
    existingDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
    serverNowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    onConfirmGenerate: (
        adminNegativeCoverAmount: Double,
        selectedReclaimedPrizes: List<PendingPayoutInCollectedDrawTicket>,
        adminDiscounts: List<InvoiceDiscountDraft>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val activeReclaimedByFolio = remember(existingReclaimedPrizes, overview.booth.id) {
        existingReclaimedPrizes
            .filter {
                (it.boothId == overview.booth.id ||
                    (overview.booth.displayBoothCode.isNotBlank() && it.boothCode.equals(overview.booth.displayBoothCode, ignoreCase = true))) &&
                    it.statusEnum.sellerLacksCash
            }
            .associateBy { it.ticketFolioUuid }
    }

    var selectedReclaimedFolios by remember(overview.booth.id) { mutableStateOf(setOf<String>()) }
    var showSelectPendingWinnersDialog by remember(overview.booth.id) { mutableStateOf(false) }

    // Admin utility discounts attached directly to this invoice (Alquiler, Energía, Recarga, Internet, Marcadores, Canguros, Adelanto de salario, Bolsas)
    var addedAdminDiscounts by remember(overview.booth.id) { mutableStateOf<List<InvoiceDiscountDraft>>(emptyList()) }
    var draftDiscountType by remember(overview.booth.id) { mutableStateOf(InvoiceDiscountType.ALQUILER) }
    var draftDiscountAmountText by remember(overview.booth.id) { mutableStateOf("") }
    var draftDiscountDetailText by remember(overview.booth.id) { mutableStateOf("") }

    val currentYearMonth = remember(serverNowMillis, timeZone.id) {
        com.example.data.repository.BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
    }
    val baseLockedUtilities = remember(existingDiscounts, overview.booth.id, currentYearMonth, timeZone.id) {
        com.example.data.repository.BoothMonthlyUtilitiesEngine.lockedUtilityReasonsForBoothInMonth(
            discounts = existingDiscounts,
            boothId = overview.booth.id,
            yearMonthKey = currentYearMonth,
            timeZone = timeZone
        )
    }
    val effectiveLockedUtilities = remember(baseLockedUtilities, addedAdminDiscounts) {
        val map = LinkedHashMap(baseLockedUtilities)
        addedAdminDiscounts.forEach { d ->
            if (com.example.data.repository.BoothMonthlyUtilitiesEngine.isUtilityType(d.type)) {
                map.putIfAbsent(d.type, "${d.type.labelEs} ya fue agregado en esta misma factura.")
            }
        }
        map
    }
    val suggestedUtilityAmounts = remember(overview.booth.monthlyRentAmount, overview.booth.monthlyElectricityAmount) {
        mapOf(
            InvoiceDiscountType.ALQUILER to overview.booth.monthlyRentAmount,
            InvoiceDiscountType.ENERGIA to overview.booth.monthlyElectricityAmount
        )
    }

    val parsedPendingDraftAmount = draftDiscountAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val effectiveAdminDiscounts = remember(addedAdminDiscounts, draftDiscountType, parsedPendingDraftAmount, draftDiscountDetailText, baseLockedUtilities) {
        val pendingAllowed = parsedPendingDraftAmount > 0.005 &&
            draftDiscountType !in baseLockedUtilities &&
            !(com.example.data.repository.BoothMonthlyUtilitiesEngine.isUtilityType(draftDiscountType) &&
                addedAdminDiscounts.any { it.type == draftDiscountType })
        if (pendingAllowed) {
            addedAdminDiscounts + InvoiceDiscountDraft(
                type = draftDiscountType,
                amount = parsedPendingDraftAmount,
                detail = draftDiscountDetailText.trim()
            )
        } else {
            addedAdminDiscounts
        }
    }
    val totalAdminDiscount = remember(effectiveAdminDiscounts) {
        effectiveAdminDiscounts.sumOf { it.amount }
    }

    val selectedReclaimedTickets = remember(overview.collectedDrawsPendingPrizes, selectedReclaimedFolios, activeReclaimedByFolio) {
        overview.collectedDrawsPendingPrizes.filter {
            it.folioUuid in selectedReclaimedFolios && !activeReclaimedByFolio.containsKey(it.folioUuid)
        }
    }
    val selectedReclaimedTotal = remember(selectedReclaimedTickets) {
        selectedReclaimedTickets.sumOf { it.prizeAmount }
    }

    val resolvedSellerId = overview.assignedSeller?.id?.ifBlank { overview.booth.assignedSellerId }
        ?: overview.booth.assignedSellerId
    val commissionLoanPlan = remember(
        overview.booth.id,
        overview.booth.isExternalRental,
        overview.sellerCompensationType,
        overview.sellerCommissionAmount,
        resolvedSellerId,
        internalLoans,
        loanFundMovements,
        payrollReceipts,
        serverNowMillis / 60_000L,
        timeZone.id
    ) {
        if (!overview.booth.isExternalRental &&
            overview.sellerCompensationType == CompensationType.PERCENTAGE &&
            resolvedSellerId.isNotBlank()
        ) {
            HrLoanEngine.evaluateCommissionLoanInstallmentDeduction(
                sellerId = resolvedSellerId,
                compensationType = overview.sellerCompensationType,
                grossCommissionAmount = overview.sellerCommissionAmount,
                loans = internalLoans,
                movements = loanFundMovements,
                receipts = payrollReceipts,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        } else {
            CommissionLoanDeductionPlan(
                grossCommissionAmount = overview.sellerCommissionAmount,
                netSellerCommissionAfterLoan = overview.sellerCommissionAmount
            )
        }
    }
    val autoLoanDeductionAmount = commissionLoanPlan.totalDeductedAmount
    val effectiveNetSellerCommission = (overview.sellerCommissionAmount - autoLoanDeductionAmount).coerceAtLeast(0.0)

    val dynamicRawBalance = remember(overview, selectedReclaimedTotal, totalAdminDiscount, effectiveNetSellerCommission) {
        overview.totalPendingSales -
            overview.totalPendingPrizes -
            effectiveNetSellerCommission -
            overview.rotatorNetMovementAmount +
            selectedReclaimedTotal -
            totalAdminDiscount
    }
    val dynamicIsNegative = dynamicRawBalance < -0.005
    val dynamicRequiredCover = if (dynamicIsNegative) abs(dynamicRawBalance) else 0.0
    // Strictly locked to the exact negative balance so Admin cannot modify it and cause accounting discrepancies
    val lockedCoverAmount = if (dynamicIsNegative) dynamicRequiredCover else 0.0
    val lockedCoverText = "${kotlin.math.round(lockedCoverAmount).toLong()}"
    val nothingToInvoice = overview.pendingDrawsCount == 0 && selectedReclaimedTickets.isEmpty()

    val previewSettlement = remember(
        overview,
        lockedCoverAmount,
        dynamicIsNegative,
        selectedReclaimedTotal,
        totalAdminDiscount,
        autoLoanDeductionAmount
    ) {
        CollectionInvoiceEngine.calculateSettlement(
            totalSales = overview.totalPendingSales,
            totalPrizes = overview.totalPendingPrizes,
            sellerCommissionAmount = overview.sellerCommissionAmount,
            rotatorMovementDeductionAmount = overview.rotatorNetMovementAmount,
            adminNegativeCoverAmount = lockedCoverAmount,
            sellerDiscountAmount = 0.0,
            reclaimedPendingPrizesAmount = selectedReclaimedTotal,
            adminDiscountAmount = totalAdminDiscount,
            loanInstallmentDeductionAmount = autoLoanDeductionAmount
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = Icons.Default.ReceiptLong,
                    contentDescription = null,
                    tint = if (dynamicIsNegative) RiskRed else ImperialTeal
                )
                Text(
                    text = if (dynamicIsNegative) "Generar Factura (Saldo Negativo)" else "Generar Factura de Cobro",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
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
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "${overview.booth.name} (${overview.booth.displayBoothCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Vendedor: ${overview.sellerDisplayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Régimen: ${overview.sellerCompensationType.labelEs}${if (overview.sellerCompensationType == CompensationType.PERCENTAGE) " (${"%.1f".format(overview.sellerCommissionPct)}%)" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ImperialTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Sorteos pendientes incluidos: ${overview.pendingDrawsCount} (Vendedor y Rotador)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Exact Pending Draws Included (by Date & Draw, regardless of Seller or Rotator)
                if (overview.pendingDraws.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_generate_invoice_pending_draws_list")
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Sorteos Pendientes a Cobrar (${overview.pendingDraws.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MidnightNavy
                            )
                            overview.pendingDraws.forEach { row ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${row.displayDate} • ${row.drawName}${if (!row.winningNumber.isNullOrBlank()) " [#${row.winningNumber}]" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "V: ${formatMoney(row.totalSales)} | P: ${formatMoney(row.totalPrize)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (row.operatorSummaries.isNotEmpty()) {
                                        Text(
                                            text = row.operatorSummaries.joinToString(" + "),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = ImperialTeal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (row.hasRotatorActivity) {
                                        val rotTag = if (row.rotatorCollectedByAdmin) "Rotador • Recibido Admin" else "Rotador"
                                        val rotPrizeSuffix = if (row.rotatorPrizesAssumedBySeller > 0.005) {
                                            " | Asume Vend. Prm: ${formatMoney(row.rotatorPrizesAssumedBySeller)}"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "$rotTag: Vta ${formatMoney(row.rotatorSales)} | PrmPag ${formatMoney(row.rotatorPrizesPaid)} (Ded. ${formatMoney(row.rotatorNetMovement)})$rotPrizeSuffix",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = BurnishedGold,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Dedicated Access to Separate Window: Pending-Payout Winning Tickets (Sorteos Ya Cobrados)
                AdminInvoicePendingWinnersAccessCard(
                    allPendingTickets = overview.collectedDrawsPendingPrizes,
                    activeReclaimedByFolio = activeReclaimedByFolio,
                    selectedTickets = selectedReclaimedTickets,
                    selectedTotal = selectedReclaimedTotal,
                    onOpenSelector = { showSelectPendingWinnersDialog = true }
                )

                // Utility Discounts Editor (Alquiler, Energía, Recarga, Internet, Marcadores, Canguros, Pago salario, Adelanto de salario, Bolsas)
                AdminInvoiceUtileriaDiscountEditor(
                    selectedType = draftDiscountType,
                    onSelectType = { draftDiscountType = it },
                    amountText = draftDiscountAmountText,
                    onAmountTextChange = { draftDiscountAmountText = it },
                    detailText = draftDiscountDetailText,
                    onDetailTextChange = { draftDiscountDetailText = it },
                    addedDiscounts = addedAdminDiscounts,
                    onAddCurrentDiscount = {
                        val amt = draftDiscountAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        if (amt > 0.005) {
                            addedAdminDiscounts = addedAdminDiscounts + InvoiceDiscountDraft(
                                type = draftDiscountType,
                                amount = amt,
                                detail = draftDiscountDetailText.trim()
                            )
                            draftDiscountAmountText = ""
                            draftDiscountDetailText = ""
                        }
                    },
                    onRemoveDiscountAt = { idx ->
                        addedAdminDiscounts = addedAdminDiscounts.filterIndexed { i, _ -> i != idx }
                    },
                    subtitle = if (isCommissionAdmin) {
                        "Como administrador por comisión, los descuentos que declare aquí se restan de su comisión de gastos operativos (${"%.1f".format(adminOperationalExpensePct)}%)."
                    } else {
                        "Seleccione el tipo de utilería y monto para que salga detallado y descontado directamente en la factura:"
                    },
                    lockedTypes = effectiveLockedUtilities,
                    suggestedAmountsByType = suggestedUtilityAmounts
                )

                // Financial Breakdown
                InvoiceKeyValueRow("Suma Total Venta (Puesto):", formatMoney(overview.totalPendingSales), ImperialTeal)
                if (overview.hasRotatorMovement && overview.sellerCompensationType == CompensationType.PERCENTAGE) {
                    InvoiceKeyValueRow(
                        label = "Venta Propia Vendedor (Base Com., sin Rotador):",
                        value = formatMoney(overview.sellerOwnPendingSales),
                        valueColor = ImperialTeal
                    )
                }
                InvoiceKeyValueRow("Premio Total (Puesto):", "-${formatMoney(overview.totalPendingPrizes)}", RiskRed)
                if (overview.hasRotatorPrizesAssumedBySeller) {
                    if (overview.sellerOwnPendingPrizes > 0.005) {
                        InvoiceKeyValueRow(
                            label = "  • Premios Propios Vendedor:",
                            value = "-${formatMoney(overview.sellerOwnPendingPrizes)}",
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.2.dp, BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_generate_invoice_rotator_assumed_prizes_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            InvoiceKeyValueRow(
                                label = "Pago Premios Vendidos por Rotador:",
                                value = "-${formatMoney(overview.rotatorPendingPrizesAssumedBySeller)}",
                                valueColor = RiskRed,
                                bold = true
                            )
                            Text(
                                text = "Premios de sorteos pendientes vendidos por el rotador que asume el vendedor (no incluye sorteos ya cobrados).",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                            if (overview.rotatorPrizesAssumedDetail.isNotBlank()) {
                                Text(
                                    text = overview.rotatorPrizesAssumedDetail,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                    if (overview.rotatorPendingPrizesPaid > 0.005) {
                        InvoiceKeyValueRow(
                            label = "  • Premios ya Pagados por Rotador:",
                            value = "-${formatMoney(overview.rotatorPendingPrizesPaid)}",
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                InvoiceKeyValueRow(
                    label = if (overview.sellerCompensationType == CompensationType.PERCENTAGE) {
                        "Deducción Comisión (${"%.1f".format(overview.sellerCommissionPct)}%):"
                    } else {
                        "Comisión Vendedor (Salario Fijo):"
                    },
                    value = if (overview.sellerCommissionAmount > 0.0) {
                        "-${formatMoney(overview.sellerCommissionAmount)}"
                    } else {
                        formatMoney(0.0)
                    },
                    valueColor = if (overview.sellerCommissionAmount > 0.0) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (commissionLoanPlan.hasDeductionApplied) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.52f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, RiskGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_generate_invoice_loan_deduction_box")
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
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = "Deducción automática de préstamo",
                                        tint = RiskGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Deducción Cuota Préstamo",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskGreen
                                    )
                                }
                                Text(
                                    text = "+${formatMoney(commissionLoanPlan.totalDeductedAmount)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskGreen
                                )
                            }
                            Text(
                                text = "Se deduce automáticamente de la ganancia por comisión (${formatMoney(commissionLoanPlan.grossCommissionAmount)}). Comisión neta vendedor: ${formatMoney(commissionLoanPlan.netSellerCommissionAfterLoan)}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.88f)
                            )
                            commissionLoanPlan.deductedInstallments.forEach { item ->
                                val tagColor = if (item.isOverdue) RiskRed else ImperialTeal
                                val tagText = if (item.isOverdue) "Vencida ${item.dueDateLabel}" else "Hoy ${item.dueDateLabel}"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "• ${item.loan.displayFolio} • Cuota #${item.installmentNumber}/${item.totalInstallments} ($tagText)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = tagColor,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatMoney(item.amount),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = RiskGreen
                                    )
                                }
                            }
                            if (commissionLoanPlan.hasSkippedDueInstallments && commissionLoanPlan.skippedNotice.isNotBlank()) {
                                Text(
                                    text = commissionLoanPlan.skippedNotice,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = BurnishedGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else if (commissionLoanPlan.hasSkippedDueInstallments) {
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_generate_invoice_loan_skipped_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Cuota de préstamo no deducida",
                                    tint = BurnishedGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Cuota de Préstamo Pendiente (No Deducida)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                            }
                            Text(
                                text = commissionLoanPlan.skippedNotice,
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
                if (overview.hasRotatorMovement) {
                    val rotDedDisplay = if (overview.rotatorNetMovementAmount >= 0.0) {
                        "-${formatMoney(overview.rotatorNetMovementAmount)}"
                    } else {
                        "+${formatMoney(abs(overview.rotatorNetMovementAmount))}"
                    }
                    InvoiceKeyValueRow(
                        label = "Deducción Mov. Rotador (Retirado Admin):",
                        value = rotDedDisplay,
                        valueColor = RiskRed,
                        bold = true
                    )
                    if (overview.rotatorMovementDetail.isNotBlank()) {
                        Text(
                            text = overview.rotatorMovementDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (selectedReclaimedTotal > 0.0) {
                    InvoiceKeyValueRow(
                        label = "Premios Pend. Requeridos (${selectedReclaimedTickets.size}):",
                        value = "+${formatMoney(selectedReclaimedTotal)}",
                        valueColor = ImperialTeal,
                        bold = true
                    )
                }
                if (totalAdminDiscount > 0.005) {
                    InvoiceKeyValueRow(
                        label = "Descuento Utilería (${effectiveAdminDiscounts.size}):",
                        value = "-${formatMoney(totalAdminDiscount)}",
                        valueColor = RiskRed,
                        bold = true
                    )
                    Text(
                        text = CollectionInvoiceEngine.formatDiscountDraftsSummary(effectiveAdminDiscounts),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                if (dynamicIsNegative) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.4.dp, RiskRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Saldo Negativo: -${formatMoney(abs(dynamicRawBalance))}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                            }
                            Text(
                                text = "El administrador debe entregar exactamente el total del saldo negativo al vendedor (manteniendo su deducción de comisión) para dejar la factura en C$ 0 y evitar inconsistencias contables. Esto se registrará como Salida de Dinero en tu Caja.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepInkText
                            )
                            OutlinedTextField(
                                value = lockedCoverText,
                                onValueChange = {},
                                readOnly = true,
                                enabled = false,
                                label = { Text("Monto obligatorio a entregar al vendedor (C$)") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Monto bloqueado",
                                        tint = RiskRed
                                    )
                                },
                                supportingText = {
                                    Text("Monto fijo (no editable) • Factura resultante: C$ 0 • Salida de Caja Admin: ${formatMoney(previewSettlement.adminCashOutflowAmount)}")
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    disabledTextColor = RiskRed,
                                    disabledBorderColor = RiskRed.copy(alpha = 0.7f),
                                    disabledLabelColor = DeepInkText,
                                    disabledSupportingTextColor = DeepInkText.copy(alpha = 0.85f),
                                    disabledTrailingIconColor = RiskRed
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_negative_cover_input")
                            )
                        }
                    }
                } else {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.4.dp, RiskGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Total Inicial Factura",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskGreen
                                )
                                Text(
                                    text = "El vendedor podrá agregar descuentos (ej. alquiler o premios pagados) antes de pagar.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = formatMoney(previewSettlement.finalPayableAmount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskGreen
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !nothingToInvoice,
                onClick = {
                    onConfirmGenerate(
                        lockedCoverAmount,
                        selectedReclaimedTickets,
                        effectiveAdminDiscounts
                    )
                },
                modifier = Modifier.testTag("confirm_generate_collection_invoice_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (dynamicIsNegative) "Generar Factura en C$ 0" else "Generar y Enviar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )

    if (showSelectPendingWinnersDialog) {
        AdminSelectPendingWinningTicketsDialog(
            booth = overview.booth,
            pendingTickets = overview.collectedDrawsPendingPrizes,
            activeReclaimedByFolio = activeReclaimedByFolio,
            initialSelectedFolios = selectedReclaimedFolios,
            onConfirmSelection = { updatedFolios ->
                selectedReclaimedFolios = updatedFolios
                showSelectPendingWinnersDialog = false
            },
            onDismiss = { showSelectPendingWinnersDialog = false }
        )
    }
}

/**
 * Modal opened from Seller's Caja area when tapping "Pagar Factura" on an Administrator's invoice.
 * Displays the full invoice detail, mandatory seller % commission deduction, optional discounts
 * (rent, electricity, etc.) with mandatory detail description, and negative-balance zero confirmation.
 */
@Composable
fun SellerPayCollectionInvoiceDialog(
    invoice: CollectionInvoiceEntity,
    eligiblePaidReclaimedPrizes: List<ReclaimedPendingPrizeEntity> = emptyList(),
    payerCompType: CompensationType = invoice.sellerCompEnum,
    payerRole: UserRole = UserRole.SELLER,
    existingDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
    boothMonthlyRent: Double = 0.0,
    boothMonthlyElectricity: Double = 0.0,
    serverNowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    onConfirmPay: (
        discountAmount: Double,
        discountDetail: String,
        confirmZeroReceipt: Boolean,
        discountedReclaimedPrizeIds: List<String>,
        manualDiscountType: InvoiceDiscountType?,
        manualDiscounts: List<InvoiceDiscountDraft>
    ) -> Unit,
    onSubmitDiscountForValidation: (
        newManualDiscounts: List<InvoiceDiscountDraft>,
        newDiscountedReclaimedPrizeIds: List<String>,
        manualDiscountType: InvoiceDiscountType?,
        discountDetail: String
    ) -> Unit = { _, _, _, _ -> },
    onDismiss: () -> Unit
) {
    var addedSellerDiscounts by remember(invoice.id) { mutableStateOf<List<InvoiceDiscountDraft>>(emptyList()) }
    var draftDiscountType by remember(invoice.id) { mutableStateOf(InvoiceDiscountType.ALQUILER) }
    var manualOtherDiscountText by remember(invoice.id) { mutableStateOf("") }
    var discountDetailText by remember(invoice.id) { mutableStateOf("") }
    var selectedReclaimedDiscountIds by remember(invoice.id) { mutableStateOf(setOf<String>()) }
    var confirmedNegativeReceipt by remember(invoice.id) { mutableStateOf(false) }

    val selectedReclaimedPrizes = remember(eligiblePaidReclaimedPrizes, selectedReclaimedDiscountIds) {
        eligiblePaidReclaimedPrizes.filter { it.id in selectedReclaimedDiscountIds }
    }
    val selectedReclaimedDiscountTotal = remember(selectedReclaimedPrizes) {
        selectedReclaimedPrizes.sumOf { it.prizeAmount }
    }
    val currentYearMonth = remember(serverNowMillis, timeZone.id) {
        com.example.data.repository.BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
    }
    val baseLockedUtilities = remember(existingDiscounts, invoice.boothId, currentYearMonth, timeZone.id) {
        com.example.data.repository.BoothMonthlyUtilitiesEngine.lockedUtilityReasonsForBoothInMonth(
            discounts = existingDiscounts,
            boothId = invoice.boothId,
            yearMonthKey = currentYearMonth,
            timeZone = timeZone
        )
    }
    val effectiveLockedUtilities = remember(baseLockedUtilities, addedSellerDiscounts) {
        val map = LinkedHashMap(baseLockedUtilities)
        addedSellerDiscounts.forEach { d ->
            if (com.example.data.repository.BoothMonthlyUtilitiesEngine.isUtilityType(d.type)) {
                map.putIfAbsent(d.type, "${d.type.labelEs} ya fue agregado en esta misma factura.")
            }
        }
        map
    }
    val suggestedUtilityAmounts = remember(boothMonthlyRent, boothMonthlyElectricity) {
        mapOf(
            InvoiceDiscountType.ALQUILER to boothMonthlyRent,
            InvoiceDiscountType.ENERGIA to boothMonthlyElectricity
        )
    }
    val parsedPendingDraftAmount = manualOtherDiscountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val effectiveSellerManualDiscounts = remember(
        addedSellerDiscounts,
        draftDiscountType,
        parsedPendingDraftAmount,
        discountDetailText,
        baseLockedUtilities
    ) {
        val pendingAllowed = parsedPendingDraftAmount > 0.005 &&
            draftDiscountType !in baseLockedUtilities &&
            !(com.example.data.repository.BoothMonthlyUtilitiesEngine.isUtilityType(draftDiscountType) &&
                addedSellerDiscounts.any { it.type == draftDiscountType })
        if (pendingAllowed) {
            addedSellerDiscounts + InvoiceDiscountDraft(
                type = draftDiscountType,
                amount = parsedPendingDraftAmount,
                detail = discountDetailText.trim()
            )
        } else {
            addedSellerDiscounts
        }
    }
    val parsedManualDiscount = remember(effectiveSellerManualDiscounts) {
        effectiveSellerManualDiscounts.sumOf { it.amount }
    }
    val approvedSellerDiscountAmount = invoice.sellerDiscountAmount.coerceAtLeast(0.0)
    val parsedNewDiscount = selectedReclaimedDiscountTotal + parsedManualDiscount
    val hasNewSellerDiscount = parsedNewDiscount > 0.005
    val totalEffectiveSellerDiscount = approvedSellerDiscountAmount + parsedNewDiscount

    val effectiveDiscountDetail = remember(selectedReclaimedPrizes, effectiveSellerManualDiscounts) {
        val prizePart = if (selectedReclaimedPrizes.isNotEmpty()) {
            "Pago premio(s) requerido(s): " + selectedReclaimedPrizes.joinToString(", ") {
                "${it.shortFolio} (#${it.winningNumber} ${formatMoney(it.prizeAmount)})"
            }
        } else ""
        val manualPart = CollectionInvoiceEngine.formatDiscountDraftsSummary(effectiveSellerManualDiscounts)
        when {
            prizePart.isNotBlank() && manualPart.isNotBlank() -> "$prizePart | $manualPart"
            prizePart.isNotBlank() -> prizePart
            else -> manualPart
        }
    }

    val missingDiscountDetail = hasNewSellerDiscount && effectiveDiscountDetail.trim().length < 3
    val missingNegativeConfirm = !hasNewSellerDiscount && invoice.isNegativeBalance && !confirmedNegativeReceipt

    val settlement = remember(invoice, totalEffectiveSellerDiscount) {
        CollectionInvoiceEngine.calculateSettlement(
            totalSales = invoice.totalSales,
            totalPrizes = invoice.totalPrizes,
            sellerCommissionAmount = invoice.sellerCommissionAmount,
            rotatorMovementDeductionAmount = invoice.rotatorMovementDeductionAmount,
            adminNegativeCoverAmount = invoice.adminNegativeCoverAmount,
            sellerDiscountAmount = totalEffectiveSellerDiscount,
            reclaimedPendingPrizesAmount = invoice.reclaimedPendingPrizesAmount,
            adminDiscountAmount = invoice.adminDiscountAmount,
            loanInstallmentDeductionAmount = invoice.loanInstallmentDeductionAmount
        )
    }
    val drawDetails = remember(invoice.includedDrawDetailsCsv) {
        CollectionInvoiceEngine.parseDrawDetails(invoice.includedDrawDetailsCsv)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Payments, contentDescription = null, tint = ImperialTeal)
                    Text(
                        text = if (invoice.isNegativeBalance) "Confirmar Factura en C$ 0" else "Pagar Factura de Cobro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "${invoice.invoiceFolio} • Emitida por ${invoice.adminName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header Summary
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "${invoice.boothName} (${invoice.boothCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Vendedor: ${invoice.sellerName} • ${invoice.pendingDrawsCount} sorteo(s) a cobrar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Último retiro previo: ${invoice.lastCollectedDrawDate} (${invoice.lastCollectedDrawName})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Compact Draw List
                if (drawDetails.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Detalle de Sorteos en Factura (${drawDetails.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MidnightNavy
                            )
                            drawDetails.forEach { d ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${d.displayDate} • ${d.drawName} [#${d.winningNumber}]",
                                            style = MaterialTheme.typography.labelSmall,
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
                                    if (d.operatorsLabel.isNotBlank()) {
                                        Text(
                                            text = d.operatorsLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = ImperialTeal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Core Financial Lines (including mandatory % commission deduction and rotator movement deduction)
                val invoiceHasRotatorMovement = invoice.rotatorSalesAmount > 0.005 ||
                    invoice.rotatorPrizesPaidAmount > 0.005 ||
                    abs(invoice.rotatorMovementDeductionAmount) > 0.005
                InvoiceKeyValueRow("Suma Total Venta (Puesto):", formatMoney(invoice.totalSales), ImperialTeal)
                if (invoiceHasRotatorMovement && invoice.sellerCompEnum == CompensationType.PERCENTAGE) {
                    InvoiceKeyValueRow(
                        label = "Venta Propia Vendedor (Base Com., sin Rotador):",
                        value = formatMoney(invoice.sellerOwnSales),
                        valueColor = ImperialTeal
                    )
                }
                InvoiceKeyValueRow("Premio Total (Puesto):", "-${formatMoney(invoice.totalPrizes)}", RiskRed)
                if (invoice.rotatorPrizesAssumedBySellerAmount > 0.005) {
                    if (invoice.sellerOwnPrizes > 0.005) {
                        InvoiceKeyValueRow(
                            label = "  • Premios Propios Vendedor:",
                            value = "-${formatMoney(invoice.sellerOwnPrizes)}",
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.2.dp, BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller_pay_invoice_rotator_assumed_prizes_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            InvoiceKeyValueRow(
                                label = "Pago Premios Vendidos por Rotador:",
                                value = "-${formatMoney(invoice.rotatorPrizesAssumedBySellerAmount)}",
                                valueColor = RiskRed,
                                bold = true
                            )
                            Text(
                                text = "Premios de sorteos pendientes vendidos por el rotador que asume el vendedor.",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                            if (invoice.rotatorPrizesAssumedDetail.isNotBlank()) {
                                Text(
                                    text = invoice.rotatorPrizesAssumedDetail,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                    if (invoice.rotatorPrizesPaidAmount > 0.005) {
                        InvoiceKeyValueRow(
                            label = "  • Premios ya Pagados por Rotador:",
                            value = "-${formatMoney(invoice.rotatorPrizesPaidAmount)}",
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                InvoiceKeyValueRow(
                    label = if (invoice.sellerCompEnum == CompensationType.PERCENTAGE) {
                        "Comisión Vendedor (${"%.1f".format(invoice.sellerCommissionPct)}%):"
                    } else {
                        "Comisión Vendedor (Régimen Fijo):"
                    },
                    value = if (invoice.sellerCommissionAmount > 0.0) {
                        "-${formatMoney(invoice.sellerCommissionAmount)}"
                    } else {
                        formatMoney(0.0)
                    },
                    valueColor = if (invoice.sellerCommissionAmount > 0.0) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (invoice.loanInstallmentDeductionAmount > 0.005) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller_pay_invoice_loan_deduction_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            InvoiceKeyValueRow(
                                label = "Cuota Préstamo Deducida (de Comisión):",
                                value = "+${formatMoney(invoice.loanInstallmentDeductionAmount)}",
                                valueColor = RiskGreen,
                                bold = true
                            )
                            InvoiceKeyValueRow(
                                label = "Comisión Neta Vendedor:",
                                value = "-${formatMoney(invoice.netSellerCommissionAmount)}",
                                valueColor = ImperialTeal
                            )
                            if (invoice.loanInstallmentDeductionDetail.isNotBlank()) {
                                Text(
                                    text = invoice.loanInstallmentDeductionDetail,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = DeepInkText.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
                if (invoiceHasRotatorMovement) {
                    val rotDedText = if (invoice.rotatorMovementDeductionAmount >= 0.0) {
                        "-${formatMoney(invoice.rotatorMovementDeductionAmount)}"
                    } else {
                        "+${formatMoney(abs(invoice.rotatorMovementDeductionAmount))}"
                    }
                    InvoiceKeyValueRow(
                        label = "Deducción Mov. Rotador:",
                        value = rotDedText,
                        valueColor = RiskRed,
                        bold = true
                    )
                    if (invoice.rotatorMovementDetail.isNotBlank()) {
                        Text(
                            text = invoice.rotatorMovementDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (invoice.adminDiscountAmount > 0.005) {
                    InvoiceKeyValueRow(
                        label = "Descuento Utilería (Admin):",
                        value = "-${formatMoney(invoice.adminDiscountAmount)}",
                        valueColor = RiskRed,
                        bold = true
                    )
                    if (invoice.adminDiscountDetail.isNotBlank()) {
                        Text(
                            text = "Detalle Admin: ${invoice.adminDiscountDetail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (invoice.reclaimedPendingPrizesAmount > 0.005 || invoice.reclaimedPendingPrizesCount > 0) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, RiskRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller_pay_dialog_reclaimed_prizes_callout")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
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
                                        contentDescription = "Retiro de premios pendientes incluido",
                                        tint = RiskRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Retiro de Premios Pendientes (${invoice.reclaimedPendingPrizesCount})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskRed
                                    )
                                }
                                Text(
                                    text = "+${formatMoney(invoice.reclaimedPendingPrizesAmount)}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskRed
                                )
                            }
                            if (invoice.reclaimedPendingPrizeFoliosCsv.isNotBlank()) {
                                Text(
                                    text = "Boletos de sorteos cobrados: ${invoice.reclaimedPendingPrizeFoliosCsv}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = DeepInkText
                                )
                            }
                            Text(
                                text = "Al confirmar el pago de esta factura, el estado de estos premios pasará a: Retenido por el Administrador.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.88f)
                            )
                        }
                    }
                }

                // Negative balance cover confirmation block
                if (invoice.isNegativeBalance) {
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, RiskAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Factura con Saldo Negativo Cubierto por Administrador",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            InvoiceKeyValueRow("Saldo negativo original:", "-${formatMoney(abs(invoice.rawBalanceAfterCommission))}", RiskRed)
                            InvoiceKeyValueRow("Dinero entregado por Admin:", "+${formatMoney(invoice.adminNegativeCoverAmount)}", RiskGreen)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = confirmedNegativeReceipt,
                                    onCheckedChange = { confirmedNegativeReceipt = it },
                                    modifier = Modifier.testTag("seller_confirm_negative_receipt_checkbox")
                                )
                                Text(
                                    text = "Confirmo que recibí ${formatMoney(invoice.adminNegativeCoverAmount)} entregados por ${invoice.adminName} para dejar esta factura en C$ 0.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }

                // Show already-approved Seller discount (after Admin validation & resend)
                if (approvedSellerDiscountAmount > 0.005) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.3.dp, RiskGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller_approved_discount_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Descuento Validado por Admin",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskGreen
                                )
                                Text(
                                    text = "-${formatMoney(approvedSellerDiscountAmount)}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskGreen
                                )
                            }
                            if (invoice.sellerDiscountDetail.isNotBlank()) {
                                Text(
                                    text = invoice.sellerDiscountDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                // Seller Optional Discounts Section (Paid Reclaimed Prizes + Rent/Electricity/Expenses)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Agregar Descuento a la Factura (Opcional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )

                        // Paid winning tickets whose cash was previously reclaimed by Admin
                        if (eligiblePaidReclaimedPrizes.isNotEmpty()) {
                            Surface(
                                color = RiskGreenContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.2.dp, RiskGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("seller_discount_reclaimed_prizes_panel")
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Descontar Premios Pagados (Dinero Requerido por Admin)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskGreen
                                    )
                                    Text(
                                        text = "Selecciona los boletos ganadores que ya pagaste al cliente para descontar su monto de esta factura:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText.copy(alpha = 0.85f)
                                    )
                                    eligiblePaidReclaimedPrizes.forEach { rec ->
                                        val checked = rec.id in selectedReclaimedDiscountIds
                                        Surface(
                                            color = if (checked) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, if (checked) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("seller_discount_reclaimed_item_${rec.shortFolio}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { isNowChecked ->
                                                        selectedReclaimedDiscountIds = if (isNowChecked) {
                                                            selectedReclaimedDiscountIds + rec.id
                                                        } else {
                                                            selectedReclaimedDiscountIds - rec.id
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("seller_discount_reclaimed_checkbox_${rec.shortFolio}")
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${rec.shortFolio} • Nº #${rec.winningNumber} (${rec.drawName})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "Pagado al cliente • Requerido en ${rec.sourceInvoiceFolio}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = "-${formatMoney(rec.prizeAmount)}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = RiskGreen
                                                )
                                            }
                                        }
                                    }
                                    if (selectedReclaimedDiscountTotal > 0.0) {
                                        InvoiceKeyValueRow(
                                            label = "Descuento por Premios Pagados:",
                                            value = "-${formatMoney(selectedReclaimedDiscountTotal)}",
                                            valueColor = RiskGreen,
                                            bold = true
                                        )
                                    }
                                }
                            }
                        }

                        AdminInvoiceUtileriaDiscountEditor(
                            selectedType = draftDiscountType,
                            onSelectType = { draftDiscountType = it },
                            amountText = manualOtherDiscountText,
                            onAmountTextChange = { manualOtherDiscountText = it },
                            detailText = discountDetailText,
                            onDetailTextChange = { discountDetailText = it },
                            addedDiscounts = addedSellerDiscounts,
                            onAddCurrentDiscount = {
                                val amt = manualOtherDiscountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                if (amt > 0.005) {
                                    addedSellerDiscounts = addedSellerDiscounts + InvoiceDiscountDraft(
                                        type = draftDiscountType,
                                        amount = amt,
                                        detail = discountDetailText.trim()
                                    )
                                    manualOtherDiscountText = ""
                                    discountDetailText = ""
                                }
                            },
                            onRemoveDiscountAt = { idx ->
                                addedSellerDiscounts = addedSellerDiscounts.filterIndexed { i, _ -> i != idx }
                            },
                            title = "Descuento de Utilería del Puesto (Opcional)",
                            subtitle = "Seleccione el tipo de descuento y monto; quedará registrado para evaluación del Departamento de Caja:",
                            tagPrefix = "seller_invoice",
                            lockedTypes = effectiveLockedUtilities,
                            suggestedAmountsByType = suggestedUtilityAmounts
                        )
                    }
                }

                if (hasNewSellerDiscount) {
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, RiskAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("seller_discount_requires_admin_validation_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Requiere validación del Administrador",
                                tint = RiskAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Al agregar un descuento modificas el monto original de la factura. No puedes pagarla directamente; debes enviarla al Administrador para validar el cambio (aceptar o eliminar el descuento) y recibirla actualizada.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInkText
                            )
                        }
                    }
                }

                // Final Live Total Banner
                Surface(
                    color = when {
                        hasNewSellerDiscount -> RiskAmberContainer.copy(alpha = 0.65f)
                        settlement.finalPayableAmount > 0.0 -> ImperialTeal.copy(alpha = 0.14f)
                        else -> RiskGreenContainer
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.8.dp,
                        when {
                            hasNewSellerDiscount -> RiskAmber
                            settlement.finalPayableAmount > 0.0 -> ImperialTeal
                            else -> RiskGreen
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (approvedSellerDiscountAmount > 0.005) {
                            InvoiceKeyValueRow("Descuento aprobado:", "-${formatMoney(approvedSellerDiscountAmount)}", RiskGreen)
                        }
                        if (hasNewSellerDiscount) {
                            InvoiceKeyValueRow("Nuevo descuento propuesto:", "-${formatMoney(parsedNewDiscount)}", RiskAmber)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasNewSellerDiscount) "Nuevo Total Propuesto" else "Total Neto a Pagar",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = when {
                                        hasNewSellerDiscount -> RiskAmber
                                        settlement.finalPayableAmount > 0.0 -> ImperialTeal
                                        else -> RiskGreen
                                    }
                                )
                                Text(
                                    text = if (hasNewSellerDiscount) {
                                        "Se enviará al Administrador para aceptar o eliminar el descuento antes de pagar."
                                    } else {
                                        "Al confirmar, los ${invoice.pendingDrawsCount} sorteos pasan a Cobrado y la factura queda Pendiente por Confirmar."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatMoney(settlement.finalPayableAmount),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp
                                ),
                                color = when {
                                    hasNewSellerDiscount -> RiskAmber
                                    settlement.finalPayableAmount > 0.0 -> ImperialTeal
                                    else -> RiskGreen
                                }
                            )
                        }
                        if (settlement.adminCashOutflowAmount > 0.0) {
                            Text(
                                text = "Salida registrada en Caja del Administrador: ${formatMoney(settlement.adminCashOutflowAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (hasNewSellerDiscount) {
                Button(
                    enabled = !missingDiscountDetail,
                    onClick = {
                        onSubmitDiscountForValidation(
                            effectiveSellerManualDiscounts,
                            selectedReclaimedPrizes.map { it.id },
                            effectiveSellerManualDiscounts.firstOrNull()?.type,
                            effectiveDiscountDetail
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskAmber),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("seller_send_discount_validation_btn")
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Enviar para Validar Descuento", fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    enabled = !missingNegativeConfirm,
                    onClick = {
                        onConfirmPay(
                            approvedSellerDiscountAmount,
                            invoice.sellerDiscountDetail,
                            confirmedNegativeReceipt,
                            emptyList(),
                            null,
                            emptyList()
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_seller_pay_invoice_btn")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (invoice.isNegativeBalance) "Confirmar y Cobrar Sorteos" else "Pagar Factura de Cobro")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Cancelar") }
        }
    )
}

/**
 * Full detailed report dialog for a [CollectionInvoiceEntity], accessible to Seller, Admin,
 * Cashier, Owner, and Management, with one-tap thermal printing support.
 */
@Composable
fun CollectionInvoiceReportDialog(
    invoice: CollectionInvoiceEntity,
    viewerRole: UserRole,
    timeZone: TimeZone,
    onPrintReport: (android.content.Context, CollectionInvoiceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val drawDetails = remember(invoice.includedDrawDetailsCsv) {
        CollectionInvoiceEngine.parseDrawDetails(invoice.includedDrawDetailsCsv)
    }

    val statusColor = when (invoice.statusEnum) {
        CollectionInvoiceStatus.PENDING_COLLECTION -> RiskAmber
        CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW -> RiskAmber
        CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM -> InfoBlue
        CollectionInvoiceStatus.PAYMENT_RECEIVED -> RiskGreen
        CollectionInvoiceStatus.DELIVERED_TO_TREASURY -> ImperialTeal
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reporte de Factura",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = invoice.statusEnum.labelForRole(viewerRole),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "${invoice.invoiceFolio} • ${if (invoice.isExternalRental) "Entorno Externo (BD Aislada)" else "Corporativo Interno"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("collection_invoice_report_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        InvoiceKeyValueRow("Puesto:", "${invoice.boothName} (${invoice.boothCode})", MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow("Vendedor:", invoice.sellerName, MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow(
                            "Régimen:",
                            "${invoice.sellerCompEnum.labelEs}${if (invoice.sellerCompEnum == CompensationType.PERCENTAGE) " (${"%.1f".format(invoice.sellerCommissionPct)}%)" else ""}",
                            ImperialTeal
                        )
                        InvoiceKeyValueRow("Administrador:", invoice.adminName, MaterialTheme.colorScheme.onSurface)
                        InvoiceKeyValueRow("Últ. Retiro Previo:", "${invoice.lastCollectedDrawDate} (${invoice.lastCollectedDrawName})", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Draw Breakdown Table
                if (drawDetails.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MidnightNavy)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Sorteo", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.7f))
                                Text("#", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(0.5f))
                                Text("Venta", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("Premio", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                            }
                            drawDetails.forEachIndexed { idx, d ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface)
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1.7f)) {
                                        Text(d.drawName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(d.displayDate, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (d.operatorsLabel.isNotBlank()) {
                                            Text(d.operatorsLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = ImperialTeal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Text(d.winningNumber, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, modifier = Modifier.weight(0.5f))
                                    Text(formatMoney(d.totalSales), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                    Text(formatMoney(d.totalPrizes), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp), color = if (d.totalPrizes > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Financial Totals
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val reportHasRotator = invoice.rotatorSalesAmount > 0.005 ||
                        invoice.rotatorPrizesPaidAmount > 0.005 ||
                        abs(invoice.rotatorMovementDeductionAmount) > 0.005
                    InvoiceKeyValueRow("Suma Total Venta:", formatMoney(invoice.totalSales), ImperialTeal)
                    if (reportHasRotator && invoice.sellerCompEnum == CompensationType.PERCENTAGE) {
                        InvoiceKeyValueRow(
                            label = "Venta Propia Vendedor (Base Com., sin Rotador):",
                            value = formatMoney(invoice.sellerOwnSales),
                            valueColor = ImperialTeal
                        )
                    }
                    InvoiceKeyValueRow("Premio Total:", "-${formatMoney(invoice.totalPrizes)}", RiskRed)
                    if (invoice.rotatorPrizesAssumedBySellerAmount > 0.005) {
                        if (invoice.sellerOwnPrizes > 0.005) {
                            InvoiceKeyValueRow(
                                label = "  • Premios Propios Vendedor:",
                                value = "-${formatMoney(invoice.sellerOwnPrizes)}",
                                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        InvoiceKeyValueRow(
                            label = "Pago Premios Vendidos por Rotador:",
                            value = "-${formatMoney(invoice.rotatorPrizesAssumedBySellerAmount)}",
                            valueColor = RiskRed,
                            bold = true
                        )
                        if (invoice.rotatorPrizesAssumedDetail.isNotBlank()) {
                            Text(
                                text = "Asume vendedor (sorteos pendientes): ${invoice.rotatorPrizesAssumedDetail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    InvoiceKeyValueRow(
                        label = if (invoice.sellerCompEnum == CompensationType.PERCENTAGE) {
                            "Comisión Vendedor (${"%.1f".format(invoice.sellerCommissionPct)}%):"
                        } else {
                            "Comisión Vendedor (Fijo):"
                        },
                        value = "-${formatMoney(invoice.sellerCommissionAmount)}",
                        valueColor = BurnishedGold
                    )
                    if (invoice.loanInstallmentDeductionAmount > 0.005) {
                        InvoiceKeyValueRow(
                            label = "Ded. Cuota Préstamo (de Comisión):",
                            value = "+${formatMoney(invoice.loanInstallmentDeductionAmount)}",
                            valueColor = RiskGreen,
                            bold = true
                        )
                        InvoiceKeyValueRow(
                            label = "  • Comisión Neta Vendedor:",
                            value = "-${formatMoney(invoice.netSellerCommissionAmount)}",
                            valueColor = ImperialTeal
                        )
                        if (invoice.loanInstallmentDeductionDetail.isNotBlank()) {
                            Text(
                                text = "Préstamo deducido: ${invoice.loanInstallmentDeductionDetail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (reportHasRotator) {
                        val rotDedText = if (invoice.rotatorMovementDeductionAmount >= 0.0) {
                            "-${formatMoney(invoice.rotatorMovementDeductionAmount)}"
                        } else {
                            "+${formatMoney(abs(invoice.rotatorMovementDeductionAmount))}"
                        }
                        InvoiceKeyValueRow(
                            label = "Deducción Mov. Rotador:",
                            value = rotDedText,
                            valueColor = RiskRed,
                            bold = true
                        )
                        if (invoice.rotatorMovementDetail.isNotBlank()) {
                            Text(
                                text = invoice.rotatorMovementDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (invoice.reclaimedPendingPrizesAmount > 0.0) {
                        InvoiceKeyValueRow(
                            label = "Premios Pend. Requeridos (${invoice.reclaimedPendingPrizesCount}):",
                            value = "+${formatMoney(invoice.reclaimedPendingPrizesAmount)}",
                            valueColor = ImperialTeal,
                            bold = true
                        )
                        if (invoice.reclaimedPendingPrizeFoliosCsv.isNotBlank()) {
                            Text(
                                text = "Boletos requeridos: ${invoice.reclaimedPendingPrizeFoliosCsv}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (invoice.adminDiscountAmount > 0.0) {
                        InvoiceKeyValueRow("Descuento Utilería (Admin):", "-${formatMoney(invoice.adminDiscountAmount)}", RiskRed)
                        if (invoice.adminDiscountDetail.isNotBlank()) {
                            Text(
                                text = "Detalle descuento Admin: ${invoice.adminDiscountDetail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (invoice.sellerDiscountAmount > 0.0) {
                        InvoiceKeyValueRow("Descuento Vendedor:", "-${formatMoney(invoice.sellerDiscountAmount)}", RiskRed)
                        if (invoice.sellerDiscountDetail.isNotBlank()) {
                            Text(
                                text = "Detalle descuento: ${invoice.sellerDiscountDetail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (invoice.isNegativeBalance) {
                        InvoiceKeyValueRow("Saldo Negativo Original:", "-${formatMoney(abs(invoice.rawBalanceAfterCommission))}", RiskRed)
                        InvoiceKeyValueRow("Aporte Admin (Saldo a Cero):", "+${formatMoney(invoice.adminNegativeCoverAmount)}", RiskGreen)
                    }
                    HorizontalDivider()
                    InvoiceKeyValueRow("TOTAL FACTURA:", formatMoney(invoice.finalPayableAmount), ImperialTeal, bold = true)
                    if (invoice.adminCashInflowAmount > 0.0) {
                        InvoiceKeyValueRow("Caja Admin • Entrada de Dinero:", "+${formatMoney(invoice.adminCashInflowAmount)}", RiskGreen, bold = true)
                    }
                    if (invoice.adminCashOutflowAmount > 0.0) {
                        InvoiceKeyValueRow("Caja Admin • Salida de Dinero:", "-${formatMoney(invoice.adminCashOutflowAmount)}", RiskRed, bold = true)
                    }
                }

                // Audit Timeline
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Trazabilidad de Confirmación", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("1. Emitida por Admin: ${fmt.format(Date(invoice.createdAt))}", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = if (invoice.sellerPaidAt != null) {
                                "2. Pagada/Confirmada por ${invoice.sellerPaidByName}: ${fmt.format(Date(invoice.sellerPaidAt))}"
                            } else {
                                "2. Pendiente de pago/confirmación del vendedor"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (invoice.sellerPaidAt != null) MaterialTheme.colorScheme.onSurface else RiskAmber
                        )
                        Text(
                            text = if (invoice.adminConfirmedAt != null) {
                                "3. Pago Recibido confirmado por ${invoice.adminConfirmedByName}: ${fmt.format(Date(invoice.adminConfirmedAt))}"
                            } else {
                                "3. Pendiente de confirmación (Aceptar Pago) del Administrador"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (invoice.adminConfirmedAt != null) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (invoice.deliveredToTreasuryAt != null) {
                                "4. Entregada a Caja/Finanzas (${invoice.deliveredToTreasuryByName}): ${fmt.format(Date(invoice.deliveredToTreasuryAt))}"
                            } else {
                                "4. Pendiente de entrega a Caja General / Finanzas"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (invoice.deliveredToTreasuryAt != null) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPrintReport(context, invoice) },
                modifier = Modifier.testTag("print_collection_invoice_report_btn")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Imprimir Reporte")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
internal fun InvoiceKeyValueRow(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = (if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium).copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold
            ),
            color = valueColor
        )
    }
}
