package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Parsed single draw detail row stored inside a [CollectionInvoiceEntity] for reports and receipts.
 */
data class InvoiceDrawDetailItem(
    val displayDate: String,
    val drawName: String,
    val winningNumber: String,
    val totalSales: Double,
    val totalPrizes: Double,
    val operatorsLabel: String = ""
) {
    val netResult: Double get() = totalSales - totalPrizes
}

/**
 * Consolidated withdrawal readiness summary for a single Administrator booth shown in the
 * bottom panel of Admin Caja after selecting a booth from the top swipeable strip.
 */
data class BoothCollectionOverview(
    val booth: BoothEntity,
    val assignedSeller: UserEntity?,
    val sellerDisplayName: String,
    val sellerCompensationType: CompensationType,
    val sellerCommissionPct: Double,
    val lastCollectedDrawDate: String,
    val lastCollectedDrawName: String,
    val pendingDraws: List<BoothCajaDrawRow>,
    val pendingDrawsCount: Int,
    val totalPendingSales: Double,
    val totalPendingPrizes: Double,
    val sellerCommissionAmount: Double,
    val rawBalanceAfterCommission: Double,
    val isNegativeBalance: Boolean,
    val requiredNegativeCoverAmount: Double,
    val activeOpenInvoice: CollectionInvoiceEntity?,
    val boothInvoices: List<CollectionInvoiceEntity>,
    val collectedDrawsPendingPrizes: List<PendingPayoutInCollectedDrawTicket> = emptyList(),
    /** Pending sales strictly made by the titular Seller (omitting Rotator sales; used as commission base). */
    val sellerOwnPendingSales: Double = totalPendingSales,
    /** Pending sales made by Rotators in this booth's pending draws. */
    val rotatorPendingSales: Double = 0.0,
    /** Winning prizes physically paid by Rotators in this booth's pending draws. */
    val rotatorPendingPrizesPaid: Double = 0.0,
    /** Net money movement handled by Rotator (`rotatorPendingSales - rotatorPendingPrizesPaid`), deducted from invoice total. */
    val rotatorNetMovementAmount: Double = 0.0,
    /** Count of pending draws where a Rotator operated. */
    val rotatorPendingDrawsCount: Int = 0,
    /** True when all pending rotator draws in this booth have already been collected by the Admin via Cobro Rotador. */
    val allRotatorDrawsCollectedByAdmin: Boolean = false,
    /** Human-readable detail of the Rotator movement deducted from the seller's invoice total. */
    val rotatorMovementDetail: String = "",
    /** Winning prizes on tickets sold strictly by the titular Seller in PENDING draws. */
    val sellerOwnPendingPrizes: Double = totalPendingPrizes,
    /** Total winning prizes on tickets sold by Rotator(s) in PENDING draws. */
    val rotatorPendingTotalPrizes: Double = 0.0,
    /** Winning prizes sold by Rotator(s) in PENDING (uncollected) draws that were NOT paid by the Rotator and must be assumed by the Seller (strictly excludes draws already collected by Admin). */
    val rotatorPendingPrizesAssumedBySeller: Double = 0.0,
    /** Subset of [rotatorPendingPrizesAssumedBySeller] still pending payout (Pendiente de Pago). */
    val rotatorPendingPayoutPrizesOnly: Double = 0.0,
    /** Per-draw breakdown of Rotator-sold prizes assumed by the Seller for invoice detail & audit. */
    val rotatorPrizesAssumedDetail: String = ""
) {
    val hasRotatorMovement: Boolean
        get() = abs(rotatorPendingSales) > 0.005 ||
            abs(rotatorPendingPrizesPaid) > 0.005 ||
            abs(rotatorNetMovementAmount) > 0.005 ||
            rotatorPendingTotalPrizes > 0.005

    val hasRotatorPrizesAssumedBySeller: Boolean
        get() = rotatorPendingPrizesAssumedBySeller > 0.005
}

/**
 * Alert entry emitted when a booth's uncollected net cash from pending finished draws exceeds
 * the Administrator's configured maximum cash limit per booth.
 */
data class BoothCashLimitAlert(
    val overview: BoothCollectionOverview,
    val uncollectedCashAmount: Double,
    val configuredLimit: Double,
    val excessAmount: Double
)

/**
 * Aggregated summary of all uncollected finished draws across an Administrator's booths.
 * Computes the exact count of pending draws and the net amount to collect:
 * `totalToCollectNet = totalPendingSales - totalPendingPrizes - totalPendingSellerCommission`.
 */
data class AdminPendingCollectionsSummary(
    val boothsWithPendingDrawsCount: Int,
    val totalPendingDrawsCount: Int,
    val totalPendingSales: Double,
    val totalPendingPrizes: Double,
    val totalPendingSellerCommission: Double,
    val totalToCollectNet: Double
)

/**
 * Result of computing the exact cash settlement when a Seller pays/confirms a collection invoice
 * (accounting for mandatory % commission, optional seller discounts, and Admin negative balance cover).
 */
data class InvoiceSettlementCalculation(
    val totalSales: Double,
    val totalPrizes: Double,
    val sellerCommissionAmount: Double,
    val loanInstallmentDeductionAmount: Double = 0.0,
    val netSellerCommissionAmount: Double = (sellerCommissionAmount - loanInstallmentDeductionAmount).coerceAtLeast(0.0),
    val reclaimedPendingPrizesAmount: Double = 0.0,
    val adminDiscountAmount: Double = 0.0,
    val rotatorMovementDeductionAmount: Double = 0.0,
    val rawBalanceAfterCommission: Double,
    val sellerDiscountAmount: Double,
    val adminNegativeCoverAmount: Double,
    val finalPayableAmount: Double,
    val adminCashInflowAmount: Double,
    val adminCashOutflowAmount: Double,
    val cashDirection: InvoiceCashDirection
)

/**
 * Full cash accounting breakdown (Inflows & Outflows) for an Administrator's Caja,
 * designed for live monitoring and evaluation by Caja / Finance / Management / Owner.
 */
data class AdminCajaAccountingSummary(
    val pendingCollectionInvoices: List<CollectionInvoiceEntity>,
    val pendingConfirmInvoices: List<CollectionInvoiceEntity>,
    val pendingDeliveryInvoices: List<CollectionInvoiceEntity>,
    val deliveredInvoices: List<CollectionInvoiceEntity>,
    /** Positive cash received from sellers (PAYMENT_RECEIVED, awaiting delivery to Caja/Finance). */
    val pendingDeliveryCashInflow: Double,
    /** Cash disbursed by Admin to cover negative invoices / excess discounts (PAYMENT_RECEIVED, awaiting reconciliation). */
    val pendingDeliveryCashOutflow: Double,
    /** Net cash physically held by Admin ready to transfer to Caja/Finance (Inflow - Outflow). */
    val pendingDeliveryNetCash: Double,
    val pendingDeliverySalesTotal: Double,
    val pendingDeliveryPrizesTotal: Double,
    val pendingDeliveryCommissionsTotal: Double,
    val pendingDeliverySellerDiscountsTotal: Double,
    val pendingDeliveryReclaimedPrizesTotal: Double = 0.0,
    /** Historical totals already transferred as Facturas Entregadas to Caja/Finance. */
    val deliveredCashInflow: Double,
    val deliveredCashOutflow: Double,
    val deliveredNetCash: Double,
    val deliveredCommissionsTotal: Double,
    val deliveredSellerDiscountsTotal: Double,
    val deliveredReclaimedPrizesTotal: Double = 0.0
) {
    /** Cumulative Inflows across confirmed & delivered collections. */
    val totalHistoricalInflow: Double get() = pendingDeliveryCashInflow + deliveredCashInflow
    /** Cumulative Outflows across confirmed & delivered collections. */
    val totalHistoricalOutflow: Double get() = pendingDeliveryCashOutflow + deliveredCashOutflow
    /** Cumulative Net across confirmed & delivered collections. */
    val totalHistoricalNet: Double get() = totalHistoricalInflow - totalHistoricalOutflow
}

/**
 * Exact treasury requirement settlement when Caja requires an Administrator's Caja.
 *
 * For Commission-based Administrators (`CompensationType.PERCENTAGE`):
 * - Discounts declared by the Administrator (`adminDiscountAmount`) are subtracted from the
 *   Administrator's configured operational expense commission (`operationalExpensePct%` of totalSales).
 * - Caja ONLY requires:
 *   `totalSales - totalPrizes - adminCommissionAmount - adminOperationalExpenseCommission - commissionSellersTotal`
 *   (+ any reclaimed unpaid winning prizes carried for Caja custody).
 *
 * For Fixed-Salary Administrators (`CompensationType.FIXED`):
 * - Caja requires standard net physical cash collected (`inflow - outflow`).
 */
data class AdminTreasuryRequirementBreakdown(
    val admin: UserEntity?,
    val isCommissionAdmin: Boolean,
    val invoiceCount: Int,
    val collectedDrawsCount: Int = 0,
    val totalSales: Double,
    val totalPrizes: Double,
    val reclaimedPendingPrizesTotal: Double,
    /** Total commission deducted for commission-based Sellers / Rotators (`CompensationType.PERCENTAGE`). */
    val commissionSellersTotal: Double,
    val adminCommissionPct: Double,
    val adminCommissionAmount: Double,
    val adminOperationalExpensePct: Double,
    val adminOperationalExpenseCommission: Double,
    /** Combined Admin commission percentage on collected sales (`adminCommissionPct + adminOperationalExpensePct`). */
    val totalAdminSalesCommissionPct: Double = adminCommissionPct + adminOperationalExpensePct,
    /** Combined Admin commission amount on collected sales (`adminCommissionAmount + adminOperationalExpenseCommission`). */
    val totalAdminSalesCommission: Double = adminCommissionAmount + adminOperationalExpenseCommission,
    /** Discounts declared by the Administrator on these invoices (covered by Admin's operational commission). */
    val adminDeclaredDiscountsTotal: Double,
    /** Total discounts declared by Sellers on these invoices (fixed + commission). */
    val sellerDeclaredDiscountsTotal: Double,
    /** Discounts declared on invoices of Fixed-Salary Sellers (`CompensationType.FIXED`, covered by Caja). */
    val fixedSalarySellerDiscountsTotal: Double = 0.0,
    /** Discounts declared on invoices of Commission Sellers (`CompensationType.PERCENTAGE`, covered by Admin's operational commission). */
    val commissionSellerDiscountsTotal: Double = 0.0,
    /** Discounts covered by Admin's operational expense commission (`adminDeclaredDiscountsTotal + commissionSellerDiscountsTotal`). */
    val coveredByOperationalDiscountsTotal: Double = adminDeclaredDiscountsTotal + commissionSellerDiscountsTotal,
    /** Remaining operational expense commission after subtracting discounts covered by Admin's operational commission. */
    val netOperationalCommissionRemaining: Double,
    /** Standard net cash flow (`inflow - outflow`) used for Fixed-Salary Admins. */
    val standardCashNetAmount: Double,
    /**
     * Signed result of the Commission Administrator Caja delivery formula:
     * `totalSales - commissionSellersTotal - adminOperationalExpenseCommission - fixedSalarySellerDiscountsTotal - adminCommissionAmount`
     */
    val commissionAdminCajaFormulaRaw: Double = 0.0,
    /** Non-negative amount to deliver to Caja under the Commission Administrator Caja panel formula. */
    val commissionAdminCajaFormulaAmount: Double = commissionAdminCajaFormulaRaw.coerceAtLeast(0.0),
    /** Signed balance computed by the treasury requirement formula (including prizes & reclaimed prizes) before clamping at 0.00. */
    val rawRequiredBalance: Double,
    /** Final non-negative cash amount Caja requires from this Administrator. */
    val requiredByCajaAmount: Double
)

/**
 * Complete report generated whenever an Administrator deletes an unpaid (`PENDING_COLLECTION`)
 * collection invoice, documenting the cancelled invoice snapshot and every reversal applied to
 * Seller draws, reclaimed prizes, discounts, and Caja accounting.
 */
data class DeletedPendingInvoiceReport(
    val reportFolio: String,
    val deletedAt: Long,
    val deletedByUserId: String,
    val deletedByName: String,
    val deletedByRole: UserRole,
    val deletionReason: String,
    val invoiceFolio: String,
    val isExternalRental: Boolean,
    val invoiceCreatedAt: Long,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val sellerName: String,
    val adminName: String,
    val sellerCompensationLabel: String,
    val pendingDrawsCount: Int,
    val includedDrawsSummary: String,
    val drawDetails: List<InvoiceDrawDetailItem>,
    val totalSales: Double,
    val totalPrizes: Double,
    val sellerCommissionAmount: Double,
    val adminDiscountAmount: Double,
    val adminDiscountDetail: String,
    val reclaimedPendingPrizesAmount: Double,
    val reclaimedPendingPrizesCount: Int,
    val reclaimedPendingPrizeFoliosCsv: String,
    val adminNegativeCoverAmount: Double,
    val finalPayableAmount: Double,
    val revertedDiscountsCount: Int,
    val revertedDiscountsTotal: Double,
    val revertedReclaimedPrizesCount: Int,
    val revertedReclaimedPrizesTotal: Double,
    val restoredDrawsCount: Int
)

/**
 * Pure domain calculation engine for Administrator → Seller → Caja collection invoices,
 * commission deductions, negative balance zeroing, seller discounts, and Admin Caja accounting.
 */
object CollectionInvoiceEngine {

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    /**
     * Computes seller commission deduction strictly for sellers under [CompensationType.PERCENTAGE].
     * Fixed-salary sellers yield 0.00 commission deduction on collection invoices.
     */
    fun computeSellerCommissionDeduction(
        totalSales: Double,
        compensationType: CompensationType,
        commissionPct: Double
    ): Double {
        if (compensationType != CompensationType.PERCENTAGE) return 0.0
        val safeSales = totalSales.coerceAtLeast(0.0)
        val safePct = commissionPct.coerceIn(0.0, 100.0)
        return roundMoney(safeSales * (safePct / 100.0))
    }

    /**
     * Aggregates all pending (uncollected) finished draws across an Administrator's booths:
     * - [AdminPendingCollectionsSummary.totalPendingDrawsCount]: total uncollected finished draws
     * - [AdminPendingCollectionsSummary.totalToCollectNet]: `venta - premios - comisión pago vendedor`
     */
    fun computeAdminPendingCollectionsSummary(
        boothOverviews: List<BoothCollectionOverview>
    ): AdminPendingCollectionsSummary {
        val totalDraws = boothOverviews.sumOf { it.pendingDrawsCount }
        val boothsWithPending = boothOverviews.count { it.pendingDrawsCount > 0 }
        val totalSales = roundMoney(boothOverviews.sumOf { it.totalPendingSales })
        val totalPrizes = roundMoney(boothOverviews.sumOf { it.totalPendingPrizes })
        val totalSellerComm = roundMoney(boothOverviews.sumOf { it.sellerCommissionAmount })
        val totalRotatorDed = roundMoney(boothOverviews.sumOf { it.rotatorNetMovementAmount })
        val totalToCollect = roundMoney(totalSales - totalPrizes - totalSellerComm - totalRotatorDed)
        return AdminPendingCollectionsSummary(
            boothsWithPendingDrawsCount = boothsWithPending,
            totalPendingDrawsCount = totalDraws,
            totalPendingSales = totalSales,
            totalPendingPrizes = totalPrizes,
            totalPendingSellerCommission = totalSellerComm,
            totalToCollectNet = totalToCollect
        )
    }

    /**
     * Evaluates all Administrator booths and returns those whose net uncollected cash
     * (from pending draws not yet collected) strictly exceeds their effective maximum limit
     * (per-booth custom limit if configured, otherwise [maxUncollectedCashLimit]),
     * sorted from largest excess to smallest so urgent pickups appear first.
     */
    fun evaluateBoothCashLimitAlerts(
        overviews: List<BoothCollectionOverview>,
        maxUncollectedCashLimit: Double,
        perBoothLimitOverrides: Map<String, Double> = emptyMap()
    ): List<BoothCashLimitAlert> {
        return overviews.mapNotNull { ov ->
            val rawLimit = perBoothLimitOverrides[ov.booth.id] ?: maxUncollectedCashLimit
            if (rawLimit <= 0.0) return@mapNotNull null
            val effectiveLimit = roundMoney(rawLimit)
            val uncollectedCash = roundMoney(ov.rawBalanceAfterCommission.coerceAtLeast(0.0))
            if (ov.pendingDrawsCount > 0 && uncollectedCash >= effectiveLimit) {
                BoothCashLimitAlert(
                    overview = ov,
                    uncollectedCashAmount = uncollectedCash,
                    configuredLimit = effectiveLimit,
                    excessAmount = roundMoney((uncollectedCash - effectiveLimit).coerceAtLeast(0.0))
                )
            } else {
                null
            }
        }.sortedByDescending { it.excessAmount }
    }

    /**
     * Evaluates a booth's current collection readiness for the Administrator's Caja panel.
     */
    fun buildBoothOverview(
        booth: BoothEntity,
        tenantId: String,
        users: List<UserEntity>,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        invoices: List<CollectionInvoiceEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        rotatorCashCollections: List<RotatorCashCollectionEntity> = emptyList(),
        winningNumberSales: List<WinningNumberSaleEntity> = emptyList()
    ): BoothCollectionOverview {
        val assignedSeller = users.firstOrNull { it.id == booth.assignedSellerId }
        val sellerCompType = assignedSeller?.compEnum ?: CompensationType.FIXED
        val sellerCommPct = if (sellerCompType == CompensationType.PERCENTAGE) {
            (assignedSeller?.commissionPct ?: 0.0).coerceIn(0.0, 100.0)
        } else {
            0.0
        }

        val allBoothRows = SellerCajaEngine.buildBoothDrawRows(
            booth = booth,
            tenantId = tenantId,
            persistedFinishedRecords = persistedFinishedRecords,
            draws = draws,
            booths = booths,
            users = users,
            tickets = tickets,
            dailyRegistry = dailyRegistry,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            rotatorCashCollections = rotatorCashCollections,
            winningNumberSales = winningNumberSales
        )

        val boothInvoices = invoices
            .filter { it.boothId == booth.id }
            .sortedByDescending { it.createdAt }

        val activeOpenInvoice = boothInvoices.firstOrNull {
            it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION ||
                it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW ||
                it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM
        }

        val collectedRows = allBoothRows.filter { it.collectionStatus == CajaDrawCollectionStatus.COLLECTED }
        val pendingRows = allBoothRows.filter { it.collectionStatus == CajaDrawCollectionStatus.PENDING }

        val latestCollectedRow = collectedRows.firstOrNull()
        val lastCollectedDate = latestCollectedRow?.displayDate ?: "Sin retiros previos"
        val lastCollectedName = latestCollectedRow?.drawName ?: "—"

        val totalSales = roundMoney(pendingRows.sumOf { it.totalSales })
        val totalPrizes = roundMoney(pendingRows.sumOf { it.totalPrize })
        val sellerOwnSales = roundMoney(pendingRows.sumOf { it.sellerOwnSales })
        val sellerOwnPrizes = roundMoney(pendingRows.sumOf { it.sellerOwnPrize })
        val rotatorSales = roundMoney(pendingRows.sumOf { it.rotatorSales })
        val rotatorPrizesPaid = roundMoney(pendingRows.sumOf { it.rotatorPrizesPaid })
        val rotatorTotalPrizes = roundMoney(pendingRows.sumOf { it.rotatorTotalPrize })
        // Strictly from pendingRows (uncollected draws ONLY — never includes draws already collected by Admin)
        val rotatorPrizesAssumedBySeller = roundMoney(pendingRows.sumOf { it.rotatorPrizesAssumedBySeller })
        val rotatorPendingPayoutOnly = roundMoney(pendingRows.sumOf { it.rotatorPendingPayoutPrizes })
        val rotatorNetMovement = roundMoney(pendingRows.sumOf { it.rotatorNetMovement })
        val rotatorRows = pendingRows.filter { it.hasRotatorActivity }
        val allRotatorCollected = rotatorRows.isNotEmpty() && rotatorRows.all { it.rotatorCollectedByAdmin }
        val rotatorDetailText = buildRotatorMovementDetail(
            rotatorRows = rotatorRows,
            rotatorSales = rotatorSales,
            rotatorPrizesPaid = rotatorPrizesPaid,
            rotatorNetMovement = rotatorNetMovement
        )
        val rotatorPrizesAssumedDetailText = buildRotatorPrizesAssumedDetail(pendingRows)

        // Commission-based Sellers strictly calculate commission on their OWN sales (omitting Rotator draws/sales)
        val commissionDeduction = computeSellerCommissionDeduction(
            totalSales = sellerOwnSales,
            compensationType = sellerCompType,
            commissionPct = sellerCommPct
        )
        val rawBalance = roundMoney(totalSales - totalPrizes - commissionDeduction - rotatorNetMovement)
        val isNegative = rawBalance < -0.005
        val requiredCover = if (isNegative) roundMoney(abs(rawBalance)) else 0.0

        val collectedPendingPrizes = SellerCajaEngine.findPendingPayoutTicketsInCollectedDraws(
            booth = booth,
            tenantId = tenantId,
            allBoothDrawRows = allBoothRows,
            tickets = tickets,
            draws = draws,
            users = users,
            dailyRegistry = dailyRegistry,
            persistedFinishedRecords = persistedFinishedRecords,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        return BoothCollectionOverview(
            booth = booth,
            assignedSeller = assignedSeller,
            sellerDisplayName = assignedSeller?.fullName?.ifBlank { "Sin vendedor asignado" } ?: "Sin vendedor asignado",
            sellerCompensationType = sellerCompType,
            sellerCommissionPct = sellerCommPct,
            lastCollectedDrawDate = lastCollectedDate,
            lastCollectedDrawName = lastCollectedName,
            pendingDraws = pendingRows,
            pendingDrawsCount = pendingRows.size,
            totalPendingSales = totalSales,
            totalPendingPrizes = totalPrizes,
            sellerCommissionAmount = commissionDeduction,
            rawBalanceAfterCommission = rawBalance,
            isNegativeBalance = isNegative,
            requiredNegativeCoverAmount = requiredCover,
            activeOpenInvoice = activeOpenInvoice,
            boothInvoices = boothInvoices,
            collectedDrawsPendingPrizes = collectedPendingPrizes,
            sellerOwnPendingSales = sellerOwnSales,
            rotatorPendingSales = rotatorSales,
            rotatorPendingPrizesPaid = rotatorPrizesPaid,
            rotatorNetMovementAmount = rotatorNetMovement,
            rotatorPendingDrawsCount = rotatorRows.size,
            allRotatorDrawsCollectedByAdmin = allRotatorCollected,
            rotatorMovementDetail = rotatorDetailText,
            sellerOwnPendingPrizes = sellerOwnPrizes,
            rotatorPendingTotalPrizes = rotatorTotalPrizes,
            rotatorPendingPrizesAssumedBySeller = rotatorPrizesAssumedBySeller,
            rotatorPendingPayoutPrizesOnly = rotatorPendingPayoutOnly,
            rotatorPrizesAssumedDetail = rotatorPrizesAssumedDetailText
        )
    }

    fun buildRotatorPrizesAssumedDetail(pendingRows: List<BoothCajaDrawRow>): String {
        val contributing = pendingRows.filter {
            it.collectionStatus == CajaDrawCollectionStatus.PENDING && it.rotatorPrizesAssumedBySeller > 0.005
        }
        if (contributing.isEmpty()) return ""
        return contributing.joinToString(" | ") { row ->
            val rotLabel = row.rotatorNames.joinToString(", ").ifBlank { "Rotador" }
            val winTag = if (!row.winningNumber.isNullOrBlank()) " #${row.winningNumber}" else ""
            "${row.shortDisplayDate} ${row.drawName}$winTag ($rotLabel): ${formatNetCordobas(row.rotatorPrizesAssumedBySeller)}"
        }
    }

    fun buildRotatorMovementDetail(
        rotatorRows: List<BoothCajaDrawRow>,
        rotatorSales: Double,
        rotatorPrizesPaid: Double,
        rotatorNetMovement: Double
    ): String {
        if (rotatorRows.isEmpty() && abs(rotatorNetMovement) <= 0.005) return ""
        val names = rotatorRows.flatMap { it.rotatorNames }.distinct().joinToString(", ").ifBlank { "Rotador" }
        val folios = rotatorRows.flatMap { it.rotatorCollectionFolios }.distinct()
        val statusSuffix = if (folios.isNotEmpty()) {
            " • Retirado por Admin (${folios.joinToString(", ")})"
        } else {
            " • En poder del Rotador"
        }
        return "$names: Ventas ${formatNetCordobas(rotatorSales)} - Prem. Pag. ${formatNetCordobas(rotatorPrizesPaid)} = ${formatNetCordobas(rotatorNetMovement)}$statusSuffix"
    }

    /**
     * Calculates exact settlement figures when generating an invoice or when the Seller pays/confirms it.
     *
     * Rules:
     * - Mandatory commission deduction is ALWAYS applied for % commission sellers.
     * - If rawBalanceAfterCommission < 0, the Administrator contributes [adminNegativeCoverAmount]
     *   (typically equal to abs(rawBalanceAfterCommission)) so the invoice becomes C$ 0.00,
     *   recorded as an OUTFLOW (Salida de Dinero) in the Administrator's Caja accounting.
     * - Any seller discounts (e.g. rent) reduce the payable balance. If discounts exceed a positive
     *   balance, final payable clamps to 0.00 and the excess is recorded as additional Admin cash outflow.
     */
    fun calculateSettlement(
        totalSales: Double,
        totalPrizes: Double,
        sellerCommissionAmount: Double,
        adminNegativeCoverAmount: Double,
        sellerDiscountAmount: Double,
        reclaimedPendingPrizesAmount: Double = 0.0,
        adminDiscountAmount: Double = 0.0,
        rotatorMovementDeductionAmount: Double = 0.0,
        loanInstallmentDeductionAmount: Double = 0.0
    ): InvoiceSettlementCalculation {
        val safeSales = roundMoney(totalSales.coerceAtLeast(0.0))
        val safePrizes = roundMoney(totalPrizes.coerceAtLeast(0.0))
        val safeComm = roundMoney(sellerCommissionAmount.coerceAtLeast(0.0))
        val safeLoanDed = roundMoney(loanInstallmentDeductionAmount.coerceIn(0.0, safeComm))
        val netSellerComm = roundMoney((safeComm - safeLoanDed).coerceAtLeast(0.0))
        val safeDiscount = roundMoney(sellerDiscountAmount.coerceAtLeast(0.0))
        val safeReclaimed = roundMoney(reclaimedPendingPrizesAmount.coerceAtLeast(0.0))
        val safeAdminDiscount = roundMoney(adminDiscountAmount.coerceAtLeast(0.0))
        val safeRotatorDed = roundMoney(rotatorMovementDeductionAmount)

        val rawBalance = roundMoney(safeSales - safePrizes - netSellerComm - safeRotatorDed + safeReclaimed - safeAdminDiscount)

        val resolvedAdminCover: Double
        val finalPayable: Double
        val cashInflow: Double
        val cashOutflow: Double
        val direction: InvoiceCashDirection

        if (rawBalance < -0.005) {
            // Negative balance invoice: Admin MUST cover the exact negative balance (+ any seller discount) so invoice closes at C$ 0.00 without accounting discrepancies
            resolvedAdminCover = roundMoney(abs(rawBalance))
            val totalAdminDisbursement = roundMoney(resolvedAdminCover + safeDiscount)
            finalPayable = 0.0
            cashInflow = 0.0
            cashOutflow = totalAdminDisbursement
            direction = if (cashOutflow > 0.005) InvoiceCashDirection.OUTFLOW else InvoiceCashDirection.ZERO_BALANCED
        } else {
            resolvedAdminCover = 0.0
            val afterDiscounts = roundMoney(rawBalance - safeDiscount)
            if (afterDiscounts > 0.005) {
                finalPayable = afterDiscounts
                cashInflow = afterDiscounts
                cashOutflow = 0.0
                direction = InvoiceCashDirection.INFLOW
            } else if (afterDiscounts < -0.005) {
                // Seller's rent/expenses exceeded the positive draw balance: invoice closes at 0 and Admin covers the excess
                finalPayable = 0.0
                cashInflow = 0.0
                cashOutflow = roundMoney(abs(afterDiscounts))
                direction = InvoiceCashDirection.OUTFLOW
            } else {
                finalPayable = 0.0
                cashInflow = 0.0
                cashOutflow = 0.0
                direction = InvoiceCashDirection.ZERO_BALANCED
            }
        }

        return InvoiceSettlementCalculation(
            totalSales = safeSales,
            totalPrizes = safePrizes,
            sellerCommissionAmount = safeComm,
            loanInstallmentDeductionAmount = safeLoanDed,
            netSellerCommissionAmount = netSellerComm,
            reclaimedPendingPrizesAmount = safeReclaimed,
            adminDiscountAmount = safeAdminDiscount,
            rotatorMovementDeductionAmount = safeRotatorDed,
            rawBalanceAfterCommission = rawBalance,
            sellerDiscountAmount = safeDiscount,
            adminNegativeCoverAmount = resolvedAdminCover,
            finalPayableAmount = finalPayable,
            adminCashInflowAmount = cashInflow,
            adminCashOutflowAmount = cashOutflow,
            cashDirection = direction
        )
    }

    fun formatDiscountDraftsSummary(drafts: List<InvoiceDiscountDraft>): String {
        return drafts
            .filter { it.amount > 0.005 }
            .joinToString(" | ") { item ->
                val cleanDetail = item.detail.trim()
                val amountTxt = formatNetCordobas(item.amount)
                if (cleanDetail.isNotBlank() && !cleanDetail.equals(item.type.labelEs, ignoreCase = true)) {
                    "${item.type.labelEs}: $amountTxt ($cleanDetail)"
                } else {
                    "${item.type.labelEs}: $amountTxt"
                }
            }
    }

    /**
     * Computes Administrator Caja accounting (Entradas de Dinero, Salidas de Dinero, Comisiones, Descuentos,
     * Premios Pendientes Requeridos, Saldo Neto Pendiente de Entrega y Facturas Entregadas) for evaluation by Caja / Finanzas.
     */
    fun computeAdminCajaAccounting(
        invoices: List<CollectionInvoiceEntity>
    ): AdminCajaAccountingSummary {
        val sorted = invoices.sortedByDescending { it.createdAt }
        val pendingCollection = sorted.filter {
            it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION ||
                it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW
        }
        val pendingConfirm = sorted.filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM }
        val pendingDelivery = sorted.filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED }
        val delivered = sorted.filter { it.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY }

        val pendInflow = roundMoney(pendingDelivery.sumOf { it.adminCashInflowAmount })
        val pendOutflow = roundMoney(pendingDelivery.sumOf { it.adminCashOutflowAmount })
        val delivInflow = roundMoney(delivered.sumOf { it.adminCashInflowAmount })
        val delivOutflow = roundMoney(delivered.sumOf { it.adminCashOutflowAmount })

        return AdminCajaAccountingSummary(
            pendingCollectionInvoices = pendingCollection,
            pendingConfirmInvoices = pendingConfirm,
            pendingDeliveryInvoices = pendingDelivery,
            deliveredInvoices = delivered,
            pendingDeliveryCashInflow = pendInflow,
            pendingDeliveryCashOutflow = pendOutflow,
            pendingDeliveryNetCash = roundMoney(pendInflow - pendOutflow),
            pendingDeliverySalesTotal = roundMoney(pendingDelivery.sumOf { it.totalSales }),
            pendingDeliveryPrizesTotal = roundMoney(pendingDelivery.sumOf { it.totalPrizes }),
            pendingDeliveryCommissionsTotal = roundMoney(pendingDelivery.sumOf { it.sellerCommissionAmount }),
            pendingDeliverySellerDiscountsTotal = roundMoney(pendingDelivery.sumOf { it.totalDiscountsAmount }),
            pendingDeliveryReclaimedPrizesTotal = roundMoney(pendingDelivery.sumOf { it.reclaimedPendingPrizesAmount }),
            deliveredCashInflow = delivInflow,
            deliveredCashOutflow = delivOutflow,
            deliveredNetCash = roundMoney(delivInflow - delivOutflow),
            deliveredCommissionsTotal = roundMoney(delivered.sumOf { it.sellerCommissionAmount }),
            deliveredSellerDiscountsTotal = roundMoney(delivered.sumOf { it.totalDiscountsAmount }),
            deliveredReclaimedPrizesTotal = roundMoney(delivered.sumOf { it.reclaimedPendingPrizesAmount })
        )
    }

    /**
     * Computes the exact amount Caja requires when collecting/requiring an Administrator's Caja.
     *
     * Commission-based Administrators (`CompensationType.PERCENTAGE`):
     * - Required by Caja = `totalSales - totalPrizes - adminCommission - adminOperationalExpenseCommission - commissionSellersTotal`
     *   (+ any reclaimed pending prizes held for Caja custody).
     * - Discounts declared by the Commission Administrator (`adminDiscountAmount`) are subtracted
     *   from `adminOperationalExpenseCommission` (yielding `netOperationalCommissionRemaining`) and
     *   are NOT deducted again from Caja's required total.
     *
     * Fixed-Salary Administrators (`CompensationType.FIXED`):
     * - Required by Caja = standard net cash flow (`inflow - outflow`).
     */
    fun computeAdminTreasuryRequirement(
        admin: UserEntity?,
        invoices: List<CollectionInvoiceEntity>
    ): AdminTreasuryRequirementBreakdown {
        val collectedDrawsCount = invoices.sumOf { it.pendingDrawsCount }
        val totalSales = roundMoney(invoices.sumOf { it.totalSales })
        val totalPrizes = roundMoney(invoices.sumOf { it.totalPrizes })
        val reclaimedTotal = roundMoney(invoices.sumOf { it.reclaimedPendingPrizesAmount })
        val commissionSellersTotal = roundMoney(
            invoices
                .filter { it.sellerCompEnum == CompensationType.PERCENTAGE }
                .sumOf { it.sellerCommissionAmount }
        )
        val adminDiscountsTotal = roundMoney(invoices.sumOf { it.adminDiscountAmount })
        val sellerDiscountsTotal = roundMoney(invoices.sumOf { it.sellerDiscountAmount })
        val fixedSalarySellerDiscountsTotal = roundMoney(
            invoices
                .filter { it.sellerCompEnum == CompensationType.FIXED }
                .sumOf { it.sellerDiscountAmount }
        )
        val commissionSellerDiscountsTotal = roundMoney(
            invoices
                .filter { it.sellerCompEnum == CompensationType.PERCENTAGE }
                .sumOf { it.sellerDiscountAmount }
        )
        val coveredByOpDiscountsTotal = roundMoney(adminDiscountsTotal + commissionSellerDiscountsTotal)
        val standardNet = roundMoney(
            invoices.sumOf { it.adminCashInflowAmount - it.adminCashOutflowAmount }
        )

        val isCommissionAdmin = admin != null && admin.compEnum == CompensationType.PERCENTAGE
        if (!isCommissionAdmin) {
            return AdminTreasuryRequirementBreakdown(
                admin = admin,
                isCommissionAdmin = false,
                invoiceCount = invoices.size,
                collectedDrawsCount = collectedDrawsCount,
                totalSales = totalSales,
                totalPrizes = totalPrizes,
                reclaimedPendingPrizesTotal = reclaimedTotal,
                commissionSellersTotal = commissionSellersTotal,
                adminCommissionPct = 0.0,
                adminCommissionAmount = 0.0,
                adminOperationalExpensePct = 0.0,
                adminOperationalExpenseCommission = 0.0,
                totalAdminSalesCommissionPct = 0.0,
                totalAdminSalesCommission = 0.0,
                adminDeclaredDiscountsTotal = adminDiscountsTotal,
                sellerDeclaredDiscountsTotal = sellerDiscountsTotal,
                fixedSalarySellerDiscountsTotal = fixedSalarySellerDiscountsTotal,
                commissionSellerDiscountsTotal = commissionSellerDiscountsTotal,
                coveredByOperationalDiscountsTotal = coveredByOpDiscountsTotal,
                netOperationalCommissionRemaining = 0.0,
                standardCashNetAmount = standardNet,
                commissionAdminCajaFormulaRaw = standardNet,
                commissionAdminCajaFormulaAmount = standardNet.coerceAtLeast(0.0),
                rawRequiredBalance = standardNet,
                requiredByCajaAmount = standardNet.coerceAtLeast(0.0)
            )
        }

        val safeAdminCommPct = admin!!.commissionPct.coerceIn(0.0, 100.0)
        val safeAdminOpPct = admin.operationalExpensePct.coerceIn(0.0, 100.0)
        val adminCommAmt = roundMoney(totalSales * (safeAdminCommPct / 100.0))
        val adminOpCommAmt = roundMoney(totalSales * (safeAdminOpPct / 100.0))
        val totalAdminSalesCommPct = roundMoney(safeAdminCommPct + safeAdminOpPct)
        val totalAdminSalesCommAmt = roundMoney(adminCommAmt + adminOpCommAmt)
        val netOpRemaining = roundMoney(adminOpCommAmt - coveredByOpDiscountsTotal)

        // Exact formula for Commission Admin Caja y Entrega main panel:
        // Venta total de sorteos cobrados - pago comisión vendedores por comisión
        // - total comisión gastos operativos - descuentos vendedores pago fijo
        // - (Venta total de sorteos cobrados × % comisión del Administrador)
        val commissionFormulaRaw = roundMoney(
            totalSales -
                commissionSellersTotal -
                adminOpCommAmt -
                fixedSalarySellerDiscountsTotal -
                adminCommAmt
        )

        val rawRequired = roundMoney(
            totalSales -
                totalPrizes -
                adminCommAmt -
                adminOpCommAmt -
                commissionSellersTotal -
                fixedSalarySellerDiscountsTotal +
                reclaimedTotal
        )

        return AdminTreasuryRequirementBreakdown(
            admin = admin,
            isCommissionAdmin = true,
            invoiceCount = invoices.size,
            collectedDrawsCount = collectedDrawsCount,
            totalSales = totalSales,
            totalPrizes = totalPrizes,
            reclaimedPendingPrizesTotal = reclaimedTotal,
            commissionSellersTotal = commissionSellersTotal,
            adminCommissionPct = safeAdminCommPct,
            adminCommissionAmount = adminCommAmt,
            adminOperationalExpensePct = safeAdminOpPct,
            adminOperationalExpenseCommission = adminOpCommAmt,
            totalAdminSalesCommissionPct = totalAdminSalesCommPct,
            totalAdminSalesCommission = totalAdminSalesCommAmt,
            adminDeclaredDiscountsTotal = adminDiscountsTotal,
            sellerDeclaredDiscountsTotal = sellerDiscountsTotal,
            fixedSalarySellerDiscountsTotal = fixedSalarySellerDiscountsTotal,
            commissionSellerDiscountsTotal = commissionSellerDiscountsTotal,
            coveredByOperationalDiscountsTotal = coveredByOpDiscountsTotal,
            netOperationalCommissionRemaining = netOpRemaining,
            standardCashNetAmount = standardNet,
            commissionAdminCajaFormulaRaw = commissionFormulaRaw,
            commissionAdminCajaFormulaAmount = commissionFormulaRaw.coerceAtLeast(0.0),
            rawRequiredBalance = rawRequired,
            requiredByCajaAmount = rawRequired.coerceAtLeast(0.0)
        )
    }

    fun encodeDrawKeys(rows: List<BoothCajaDrawRow>): String =
        rows.joinToString(",") { "${it.drawId}|${it.shiftDayKey}" }

    fun parseDrawKeys(csv: String): Set<Pair<String, String>> =
        csv.split(",")
            .mapNotNull { token ->
                val parts = token.trim().split("|")
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    parts[0] to parts[1]
                } else null
            }
            .toSet()

    fun encodeDrawDetails(rows: List<BoothCajaDrawRow>): String =
        rows.joinToString("\n") { row ->
            val safeName = row.drawName.replace("|", "-").replace("\n", " ")
            val win = row.winningNumber ?: "--"
            val safeOperators = row.operatorSummaries
                .joinToString(" + ")
                .replace("|", "-")
                .replace("\n", " ")
            "${row.displayDate}|$safeName|$win|${"%.2f".format(Locale.US, row.totalSales)}|${"%.2f".format(Locale.US, row.totalPrize)}|$safeOperators"
        }

    fun parseDrawDetails(csv: String): List<InvoiceDrawDetailItem> {
        if (csv.isBlank()) return emptyList()
        return csv.split("\n").mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size >= 5) {
                InvoiceDrawDetailItem(
                    displayDate = parts[0],
                    drawName = parts[1],
                    winningNumber = parts[2],
                    totalSales = parts[3].toDoubleOrNull() ?: 0.0,
                    totalPrizes = parts[4].toDoubleOrNull() ?: 0.0,
                    operatorsLabel = parts.getOrNull(5).orEmpty().trim()
                )
            } else null
        }
    }

    fun buildInvoiceFolio(serverNowMillis: Long, boothCode: String, sequenceSuffix: String): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(serverNowMillis))
        val cleanBooth = boothCode.filter { it.isLetterOrDigit() }.takeLast(4).uppercase().ifBlank { "PST" }
        return "FAC-$datePart-$cleanBooth-${sequenceSuffix.uppercase()}"
    }

    /**
     * Builds thermal-printable report lines for a [CollectionInvoiceEntity] so both Seller and Admin
     * (and Caja/Owner/Management) can print or audit the full invoice receipt.
     */
    fun buildPrintableReportLines(
        invoice: CollectionInvoiceEntity,
        viewerRole: UserRole,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        val details = parseDrawDetails(invoice.includedDrawDetailsCsv)
        return buildList {
            add("Folio: ${invoice.invoiceFolio}")
            add("Estado: ${invoice.statusEnum.labelForRole(viewerRole)}")
            add("Entorno: ${if (invoice.isExternalRental) "Externo (BD Aislada)" else "Corporativo Interno"}")
            add("Emitida: ${fmt.format(Date(invoice.createdAt))}")
            add("--------------------------------")
            add("Puesto: ${invoice.boothName} (${invoice.boothCode})")
            add("Vendedor: ${invoice.sellerName}")
            add("Régimen: ${invoice.sellerCompEnum.labelEs}${if (invoice.sellerCompEnum == CompensationType.PERCENTAGE) " (${"%.1f".format(invoice.sellerCommissionPct)}%)" else ""}")
            add("Admin: ${invoice.adminName}")
            add("Últ. Retiro: ${invoice.lastCollectedDrawDate} (${invoice.lastCollectedDrawName})")
            add("--------------------------------")
            add("SORTEOS INCLUIDOS (${invoice.pendingDrawsCount}):")
            details.forEach { d ->
                add("${d.displayDate} ${d.drawName} [#${d.winningNumber}]")
                if (d.operatorsLabel.isNotBlank()) {
                    add("  Op: ${d.operatorsLabel}")
                }
                add("  Vta: ${formatNetCordobas(d.totalSales)} | Prm: ${formatNetCordobas(d.totalPrizes)}")
            }
            add("--------------------------------")
            add("Suma Total Venta:  ${formatNetCordobas(invoice.totalSales)}")
            val hasRotatorActivity = abs(invoice.rotatorSalesAmount) > 0.005 ||
                abs(invoice.rotatorPrizesPaidAmount) > 0.005 ||
                abs(invoice.rotatorMovementDeductionAmount) > 0.005
            if (hasRotatorActivity && invoice.sellerCompEnum == CompensationType.PERCENTAGE) {
                add("Venta Propia Vend.:${formatNetCordobas(invoice.sellerOwnSales)} (Base Com.)")
            }
            add("Premio Total:     -${formatNetCordobas(invoice.totalPrizes)}")
            if (invoice.rotatorPrizesAssumedBySellerAmount > 0.005) {
                if (invoice.sellerOwnPrizes > 0.005) {
                    add("  Prem. Prop. Vend.: -${formatNetCordobas(invoice.sellerOwnPrizes)}")
                }
                add("Pago Prem. Vend. Rotador: -${formatNetCordobas(invoice.rotatorPrizesAssumedBySellerAmount)}")
                if (invoice.rotatorPrizesAssumedDetail.isNotBlank()) {
                    add("  ${invoice.rotatorPrizesAssumedDetail}")
                }
                if (invoice.rotatorPrizesPaidAmount > 0.005) {
                    add("  Prem. Pag. Rotador:-${formatNetCordobas(invoice.rotatorPrizesPaidAmount)}")
                }
            }
            if (invoice.sellerCompEnum == CompensationType.PERCENTAGE) {
                add("Comisión (${"%.1f".format(invoice.sellerCommissionPct)}%): -${formatNetCordobas(invoice.sellerCommissionAmount)}")
                if (invoice.loanInstallmentDeductionAmount > 0.005) {
                    add("Ded. Cuota Préstamo (+): +${formatNetCordobas(invoice.loanInstallmentDeductionAmount)}")
                    add("Comisión Neta Vend.: -${formatNetCordobas(invoice.netSellerCommissionAmount)}")
                    if (invoice.loanInstallmentDeductionDetail.isNotBlank()) {
                        add("  Préstamo: ${invoice.loanInstallmentDeductionDetail}")
                    }
                }
            } else {
                add("Comisión (Fijo):   C$ 0")
            }
            if (hasRotatorActivity) {
                val rotSign = if (invoice.rotatorMovementDeductionAmount >= 0.0) "-" else "+"
                add("Ded. Mov. Rotador: $rotSign${formatNetCordobas(abs(invoice.rotatorMovementDeductionAmount))}")
                if (invoice.rotatorMovementDetail.isNotBlank()) {
                    add("  ${invoice.rotatorMovementDetail}")
                }
            }
            if (invoice.reclaimedPendingPrizesAmount > 0.0) {
                add("Prem. Pend. Req. (+): +${formatNetCordobas(invoice.reclaimedPendingPrizesAmount)} (${invoice.reclaimedPendingPrizesCount})")
                if (invoice.reclaimedPendingPrizeFoliosCsv.isNotBlank()) {
                    add("  Boletos Req.: ${invoice.reclaimedPendingPrizeFoliosCsv}")
                }
            }
            if (invoice.adminDiscountAmount > 0.0) {
                add("Desc. Utilería Admin: -${formatNetCordobas(invoice.adminDiscountAmount)}")
                if (invoice.adminDiscountDetail.isNotBlank()) {
                    add("  Detalle Admin: ${invoice.adminDiscountDetail}")
                }
            }
            if (invoice.sellerDiscountAmount > 0.0) {
                add("Descuento Vend.:  -${formatNetCordobas(invoice.sellerDiscountAmount)}")
                if (invoice.sellerDiscountDetail.isNotBlank()) {
                    add("Detalle Desc.: ${invoice.sellerDiscountDetail}")
                }
            }
            if (invoice.isNegativeBalance) {
                add("Saldo Negativo:    ${formatNetCordobas(invoice.rawBalanceAfterCommission)}")
                add("Aporte Admin (+):  ${formatNetCordobas(invoice.adminNegativeCoverAmount)}")
                add("Factura Saldada:   C$ 0")
            }
            add("--------------------------------")
            add("TOTAL FACTURA:     ${formatNetCordobas(invoice.finalPayableAmount)}")
            if (invoice.adminCashInflowAmount > 0.0) {
                add("Caja Admin (ENTRADA): +${formatNetCordobas(invoice.adminCashInflowAmount)}")
            }
            if (invoice.adminCashOutflowAmount > 0.0) {
                add("Caja Admin (SALIDA):  -${formatNetCordobas(invoice.adminCashOutflowAmount)}")
            }
            invoice.sellerPaidAt?.let {
                add("Pagado/Conf. Vend.: ${fmt.format(Date(it))}")
            }
            invoice.adminConfirmedAt?.let {
                add("Confirmado Admin:   ${fmt.format(Date(it))}")
            }
            invoice.deliveredToTreasuryAt?.let {
                add("Entregado a Caja:   ${fmt.format(Date(it))}")
            }
        }
    }

    /**
     * Builds thermal-printable report lines for a [DeletedPendingInvoiceReport] documenting
     * the cancellation of an unpaid (`PENDING_COLLECTION`) invoice and all reversed effects.
     */
    fun buildDeletedInvoiceReportLines(
        report: DeletedPendingInvoiceReport,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        return buildList {
            add("REPORTE DE ELIMINACIÓN DE FACTURA")
            add("Estado Original: PENDIENTE POR COBRAR (NO PAGADA)")
            add("Folio Reporte: ${report.reportFolio}")
            add("Factura Eliminada: ${report.invoiceFolio}")
            add("Entorno: ${if (report.isExternalRental) "Externo (BD Aislada)" else "Corporativo Interno"}")
            add("Emitida: ${fmt.format(Date(report.invoiceCreatedAt))}")
            add("Eliminada: ${fmt.format(Date(report.deletedAt))}")
            add("Eliminada por: ${report.deletedByName} (${report.deletedByRole.labelEs})")
            add("Motivo: ${report.deletionReason.ifBlank { "Eliminación de factura pendiente sin pago del vendedor" }}")
            add("--------------------------------")
            add("Puesto: ${report.boothName} (${report.boothCode})")
            add("Vendedor: ${report.sellerName}")
            add("Régimen: ${report.sellerCompensationLabel}")
            add("Admin: ${report.adminName}")
            add("--------------------------------")
            add("SORTEOS RESTAURADOS A PENDIENTE (${report.restoredDrawsCount}):")
            if (report.drawDetails.isEmpty()) {
                add("  ${report.includedDrawsSummary.ifBlank { "Sin sorteos asociados" }}")
            } else {
                report.drawDetails.forEach { d ->
                    add("  ${d.displayDate} ${d.drawName} [#${d.winningNumber}]")
                    add("    Vta: ${formatNetCordobas(d.totalSales)} | Prm: ${formatNetCordobas(d.totalPrizes)}")
                }
            }
            add("--------------------------------")
            add("IMPORTES ANULADOS DE LA FACTURA:")
            add("Ventas incluidas:  ${formatNetCordobas(report.totalSales)}")
            add("Premios incluidos:-${formatNetCordobas(report.totalPrizes)}")
            add("Comisión Vend.:   -${formatNetCordobas(report.sellerCommissionAmount)}")
            if (report.adminDiscountAmount > 0.0) {
                add("Desc. Admin Anul.:-${formatNetCordobas(report.adminDiscountAmount)}")
                if (report.adminDiscountDetail.isNotBlank()) {
                    add("  Detalle: ${report.adminDiscountDetail}")
                }
            }
            if (report.reclaimedPendingPrizesAmount > 0.0) {
                add("Prem. Pend. Rev.: +${formatNetCordobas(report.reclaimedPendingPrizesAmount)} (${report.reclaimedPendingPrizesCount})")
                if (report.reclaimedPendingPrizeFoliosCsv.isNotBlank()) {
                    add("  Boletos: ${report.reclaimedPendingPrizeFoliosCsv}")
                }
            }
            if (report.adminNegativeCoverAmount > 0.0) {
                add("Aporte Neg. Anul.: ${formatNetCordobas(report.adminNegativeCoverAmount)}")
            }
            add("Total Factura Anulada: ${formatNetCordobas(report.finalPayableAmount)}")
            add("--------------------------------")
            add("REVERSIÓN CONTABLE CONFIRMADA:")
            add("• Sorteos restaurados a Pendiente: ${report.restoredDrawsCount}")
            add("• Descuentos eliminados: ${report.revertedDiscountsCount} (${formatNetCordobas(report.revertedDiscountsTotal)})")
            add("• Premios pendientes restaurados al puesto: ${report.revertedReclaimedPrizesCount} (${formatNetCordobas(report.revertedReclaimedPrizesTotal)})")
            add("• Contabilidad de Caja y Puesto sin afectación.")
        }
    }
}
