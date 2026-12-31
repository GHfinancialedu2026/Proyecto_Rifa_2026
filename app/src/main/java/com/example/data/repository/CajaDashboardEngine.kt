package com.example.data.repository

import com.example.data.local.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong

enum class CajaDashboardPeriod(val labelEs: String, val reportTitle: String) {
    ALL("Ciclo Actual", "Desde Última Entrega a Gerencia"),
    TODAY("Hoy", "Hoy (Post-Entrega Gerencia)"),
    DAYS_7("7 Días", "Últimos 7 Días (Post-Entrega Gerencia)"),
    DAYS_30("30 Días", "Últimos 30 Días (Post-Entrega Gerencia)")
}

data class CajaRetainedPrizeByAdminSummary(
    val adminId: String,
    val adminName: String,
    val heldInCajaAmount: Double,
    val heldInCajaCount: Int,
    val reversalRequestedAmount: Double,
    val reversalRequestedCount: Int,
    val heldByAdminPendingCajaAmount: Double,
    val heldByAdminPendingCajaCount: Int
) {
    val totalRetainedInCajaAmount: Double
        get() = CajaDashboardEngine.roundMoney(heldInCajaAmount + reversalRequestedAmount)

    val totalRetainedInCajaCount: Int
        get() = heldInCajaCount + reversalRequestedCount

    val totalActiveRetainedAmount: Double
        get() = CajaDashboardEngine.roundMoney(totalRetainedInCajaAmount + heldByAdminPendingCajaAmount)

    val totalActiveRetainedCount: Int
        get() = totalRetainedInCajaCount + heldByAdminPendingCajaCount
}

data class CajaDashboardSnapshot(
    val period: CajaDashboardPeriod,

    // Cutoff metadata: Dashboard figures strictly show ONLY movements AFTER the last approved delivery to Management
    val hasDeliveryToManagementCutoff: Boolean,
    val lastDeliveryToManagementAt: Long?,
    val lastDeliveryToManagementAmount: Double,
    val lastDeliveryToManagementByName: String,
    val lastDeliveryToManagementTypeLabel: String,
    val pendingDeliveryToManagementCount: Int,
    val pendingDeliveryToManagementAmount: Double,

    // 1. Live Authoritative Cash on Hand ("Total de dinero en caja - Efectivo")
    val totalCashInCaja: Double,
    val capitalBancaBaseBalance: Double,
    val afterCutoffNetAdminCashDelta: Double,
    val afterCutoffDirectExpensesDelta: Double,
    val afterCutoffPettyCashAllocationDelta: Double,

    // 2. Cantidad de Dinero recaudado (post last delivery to Management)
    val totalCollectedInflow: Double,
    val collectedOperationsCount: Int,

    // 3. Cantidad de dinero como salida a los administradores (post last delivery to Management)
    val totalOutflowToAdmins: Double,
    val adminOutflowOperationsCount: Int,

    // 4. Cantidad de dinero asignado por Gerencia (post last delivery to Management)
    val totalAssignedByManagement: Double,
    val managementFundingCount: Int,

    // 5. Total pagos operativos (post last delivery to Management)
    val totalOperationalPayments: Double,
    val operationalPaymentsCount: Int,

    // 6. Total Compras (post last delivery to Management)
    val totalPurchases: Double,
    val purchasesCount: Int,

    // 7. Total desembolso Nómina (post last delivery to Management)
    val totalPayrollDisbursements: Double,
    val payrollRunsAmount: Double,
    val payrollLiquidationsAndBenefitsAmount: Double,
    val payrollIndividualReceiptsAmount: Double,
    val payrollDisbursementsCount: Int,

    // 8. Total Dinero Girado Caja Préstamos (post last delivery to Management)
    val totalTransferredToLoanFund: Double,
    val loanTransfersCount: Int,

    // 9. Total intereses préstamos (post last delivery to Management)
    val totalLoanInterestCollected: Double,
    val loanInterestPaymentsCount: Int,

    // 10. Total capital de cuotas de préstamos abonadas (post last delivery to Management)
    val totalLoanCapitalInstallmentsPaid: Double,
    val loanCapitalPaymentsCount: Int,

    // 11. Dinero retenido al Administrador por premios de sorteos cobrados no pagados requeridos al vendedor
    val reclaimedRetainedInCajaAmount: Double,
    val reclaimedRetainedInCajaCount: Int,
    val reclaimedHeldInCajaDirectAmount: Double,
    val reclaimedHeldInCajaDirectCount: Int,
    val reclaimedReversalRequestedAmount: Double,
    val reclaimedReversalRequestedCount: Int,
    val reclaimedHeldByAdminAmount: Double,
    val reclaimedHeldByAdminCount: Int,
    val reclaimedPendingSellerPaymentAmount: Double,
    val reclaimedPendingSellerPaymentCount: Int,
    val reclaimedRetainedPostCutoffCount: Int,
    val reclaimedRetainedByAdminBreakdown: List<CajaRetainedPrizeByAdminSummary>,
    val reclaimedRetainedInCajaItems: List<ReclaimedPendingPrizeEntity>,
    val reclaimedHeldByAdminItems: List<ReclaimedPendingPrizeEntity>,

    // Helpful contextual metrics
    val loanFundCurrentBalance: Double,
    val benefitsReserveCurrentBalance: Double,
    val pendingAdminCajaInvoicesCount: Int,
    val pendingInitialFundingCount: Int,
    val pendingHrLoanRequestsCount: Int
) {
    val totalPeriodInflows: Double
        get() = CajaDashboardEngine.roundMoney(
            totalCollectedInflow + totalAssignedByManagement
        )

    val totalPeriodOutflows: Double
        get() = CajaDashboardEngine.roundMoney(
            totalOutflowToAdmins +
                totalOperationalPayments +
                totalPurchases +
                totalPayrollDisbursements +
                totalTransferredToLoanFund
        )

    val netPeriodCashFlow: Double
        get() = CajaDashboardEngine.roundMoney(totalPeriodInflows - totalPeriodOutflows)

    val totalLoanRecovered: Double
        get() = CajaDashboardEngine.roundMoney(
            totalLoanCapitalInstallmentsPaid + totalLoanInterestCollected
        )

    val totalRetainedFromAdminsActive: Double
        get() = CajaDashboardEngine.roundMoney(
            reclaimedRetainedInCajaAmount + reclaimedHeldByAdminAmount
        )

    val totalRetainedFromAdminsActiveCount: Int
        get() = reclaimedRetainedInCajaCount + reclaimedHeldByAdminCount
}

object CajaDashboardEngine {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val MANAGEMENT_DELIVERY_TYPES = setOf(
        HandoverType.CASHIER_TO_MANAGEMENT,
        HandoverType.MGMT_TO_OWNER
    )

    fun roundMoney(value: Double): Double =
        (value * 100.0).roundToLong() / 100.0

    fun periodStartMillis(
        period: CajaDashboardPeriod,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): Long? {
        if (period == CajaDashboardPeriod.ALL) return null
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis
        return when (period) {
            CajaDashboardPeriod.ALL -> null
            CajaDashboardPeriod.TODAY -> startOfToday
            CajaDashboardPeriod.DAYS_7 -> startOfToday - (6L * DAY_MS)
            CajaDashboardPeriod.DAYS_30 -> startOfToday - (29L * DAY_MS)
        }
    }

    fun buildSnapshot(
        uiState: MainUiState,
        period: CajaDashboardPeriod,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): CajaDashboardSnapshot {
        val handovers = uiState.scopedHandovers
        val cajaAdminInvoices = uiState.scopedCajaAdminInvoices
        val initialFundingInvoices = uiState.scopedCajaInitialFundingInvoices
        val cashierExpenses = uiState.scopedCashierExpenses
        val reclaimedPrizes = uiState.scopedReclaimedPendingPrizes
        val payrollRuns = uiState.scopedHrPayrollRuns
        val contractLiquidations = uiState.scopedHrContractLiquidations
        val benefitSettlements = uiState.scopedHrBenefitSettlements
        val payrollReceipts = uiState.scopedPayrollReceipts
        val loanMovements = uiState.scopedHrLoanFundMovements

        // Authoritative Cutoff Rule:
        // Caja Dashboard figures ONLY reflect movements strictly AFTER the last approved delivery of money to Management.
        // If no delivery to Management has ever occurred, cutoffMillis == null (all movements are current/pertinent).
        val lastDeliveryToManagement = handovers
            .filter {
                it.statusEnum == ApprovalStatus.APPROVED &&
                    it.typeEnum in MANAGEMENT_DELIVERY_TYPES
            }
            .maxByOrNull { it.createdAt }
        val cutoffMillis: Long? = lastDeliveryToManagement?.createdAt

        val pendingDeliveriesToManagement = handovers.filter {
            it.statusEnum == ApprovalStatus.LOCKED_PENDING &&
                it.typeEnum in MANAGEMENT_DELIVERY_TYPES
        }

        val periodMinTs = periodStartMillis(period, serverNowMillis, timeZone)

        // Strictly after the last approved delivery to Management (never includes records at or before the cutoff)
        val isAfterCutoff: (Long) -> Boolean = { ts ->
            cutoffMillis == null || ts > cutoffMillis
        }

        // Must satisfy BOTH: strictly after last delivery to Management AND within selected period chip
        val inActiveCycleAndPeriod: (Long) -> Boolean = { ts ->
            isAfterCutoff(ts) && (periodMinTs == null || ts >= periodMinTs)
        }

        // Approved ADMIN_TO_CASHIER handovers (source of truth for admin cash transfers)
        val approvedAdminHandovers = handovers.filter {
            it.statusEnum == ApprovalStatus.APPROVED &&
                it.typeEnum == HandoverType.ADMIN_TO_CASHIER
        }
        val approvedAdminHandoverIds = approvedAdminHandovers.map { it.id }.toSet()

        // Confirmed CajaAdminInvoices NOT already linked to an approved ADMIN_TO_CASHIER handover
        val standaloneConfirmedCajaAdminInvoices = cajaAdminInvoices.filter { inv ->
            inv.isConfirmedPaid &&
                (inv.linkedHandoverId.isBlank() || inv.linkedHandoverId !in approvedAdminHandoverIds)
        }

        // Reclaimed prizes authorized by Management/Owner to return cash from Caja back to Admin
        val cajaReturnedReclaimedPrizes = reclaimedPrizes.filter { prize ->
            prize.reversalAuthorizedAt != null &&
                prize.statusEnum in listOf(
                    ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC,
                    ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM,
                    ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER
                )
        }

        // --- 2. Cantidad de Dinero Recaudado (Post-Cutoff & Selected Period) ---
        var afterCutoffCollected = 0.0
        var periodCollected = 0.0
        var periodCollectedCount = 0

        approvedAdminHandovers.forEach { h ->
            if (h.netAmount > 0.005) {
                if (isAfterCutoff(h.createdAt)) {
                    afterCutoffCollected += h.netAmount
                }
                if (inActiveCycleAndPeriod(h.createdAt)) {
                    periodCollected += h.netAmount
                    periodCollectedCount++
                }
            }
        }
        standaloneConfirmedCajaAdminInvoices.forEach { inv ->
            if (inv.finalTotalRequiredByCaja > 0.005) {
                val ts = inv.cajaConfirmedAt ?: inv.updatedAt
                if (isAfterCutoff(ts)) {
                    afterCutoffCollected += inv.finalTotalRequiredByCaja
                }
                if (inActiveCycleAndPeriod(ts)) {
                    periodCollected += inv.finalTotalRequiredByCaja
                    periodCollectedCount++
                }
            }
        }

        // --- 3. Cantidad de dinero como salida a los administradores (Post-Cutoff & Selected Period) ---
        var afterCutoffAdminOutflow = 0.0
        var periodAdminOutflow = 0.0
        var periodAdminOutflowCount = 0

        approvedAdminHandovers.forEach { h ->
            if (h.netAmount < -0.005) {
                val absOut = abs(h.netAmount)
                if (isAfterCutoff(h.createdAt)) {
                    afterCutoffAdminOutflow += absOut
                }
                if (inActiveCycleAndPeriod(h.createdAt)) {
                    periodAdminOutflow += absOut
                    periodAdminOutflowCount++
                }
            }
        }
        standaloneConfirmedCajaAdminInvoices.forEach { inv ->
            if (inv.finalTotalRequiredByCaja < -0.005) {
                val absOut = abs(inv.finalTotalRequiredByCaja)
                val ts = inv.cajaConfirmedAt ?: inv.updatedAt
                if (isAfterCutoff(ts)) {
                    afterCutoffAdminOutflow += absOut
                }
                if (inActiveCycleAndPeriod(ts)) {
                    periodAdminOutflow += absOut
                    periodAdminOutflowCount++
                }
            }
        }
        cajaReturnedReclaimedPrizes.forEach { prize ->
            val ts = prize.reversalAuthorizedAt ?: prize.updatedAt
            if (prize.prizeAmount > 0.005) {
                if (isAfterCutoff(ts)) {
                    afterCutoffAdminOutflow += prize.prizeAmount
                }
                if (inActiveCycleAndPeriod(ts)) {
                    periodAdminOutflow += prize.prizeAmount
                    periodAdminOutflowCount++
                }
            }
        }

        // --- 4. Cantidad de dinero asignado por Gerencia (Post-Cutoff & Selected Period) ---
        var periodMgmtAssigned = 0.0
        var periodMgmtCount = 0
        var afterCutoffPettyCashHandovers = 0.0

        initialFundingInvoices
            .filter { it.isValidatedConfirmed }
            .forEach { inv ->
                val ts = inv.validatedAt ?: inv.createdAt
                if (inActiveCycleAndPeriod(ts)) {
                    periodMgmtAssigned += inv.amount
                    periodMgmtCount++
                }
            }

        handovers
            .filter {
                it.statusEnum == ApprovalStatus.APPROVED &&
                    it.typeEnum in listOf(
                        HandoverType.OWNER_CAPITAL_ALLOCATION,
                        HandoverType.PETTY_CASH_ALLOCATION
                    )
            }
            .forEach { h ->
                val amt = h.netAmount.coerceAtLeast(0.0)
                if (h.typeEnum == HandoverType.PETTY_CASH_ALLOCATION && isAfterCutoff(h.createdAt)) {
                    afterCutoffPettyCashHandovers += amt
                }
                if (inActiveCycleAndPeriod(h.createdAt)) {
                    periodMgmtAssigned += amt
                    periodMgmtCount++
                }
            }

        // --- 5. Total pagos operativos ("UTILITY") & 6. Total Compras ("SUPPLY") (Post-Cutoff) ---
        var afterCutoffOperational = 0.0
        var periodOperational = 0.0
        var periodOperationalCount = 0

        var afterCutoffPurchases = 0.0
        var periodPurchases = 0.0
        var periodPurchasesCount = 0

        cashierExpenses.forEach { exp ->
            val amt = exp.amount.coerceAtLeast(0.0)
            when (exp.category.uppercase(Locale.ROOT)) {
                "UTILITY" -> {
                    if (isAfterCutoff(exp.createdAt)) {
                        afterCutoffOperational += amt
                    }
                    if (inActiveCycleAndPeriod(exp.createdAt)) {
                        periodOperational += amt
                        periodOperationalCount++
                    }
                }
                "SUPPLY" -> {
                    if (isAfterCutoff(exp.createdAt)) {
                        afterCutoffPurchases += amt
                    }
                    if (inActiveCycleAndPeriod(exp.createdAt)) {
                        periodPurchases += amt
                        periodPurchasesCount++
                    }
                }
            }
        }

        // --- 7. Total desembolso Nómina (Post-Cutoff) ---
        var periodPayrollRuns = 0.0
        var periodPayrollRunsCount = 0
        payrollRuns.forEach { run ->
            if (inActiveCycleAndPeriod(run.createdAt)) {
                periodPayrollRuns += run.totalCajaDeducted.coerceAtLeast(0.0)
                periodPayrollRunsCount++
            }
        }

        var periodLiqAndBenefits = 0.0
        var periodLiqAndBenefitsCount = 0
        contractLiquidations.forEach { liq ->
            if (inActiveCycleAndPeriod(liq.createdAt)) {
                periodLiqAndBenefits += liq.netLiquidationTotal.coerceAtLeast(0.0)
                periodLiqAndBenefitsCount++
            }
        }
        benefitSettlements.forEach { ben ->
            if (inActiveCycleAndPeriod(ben.createdAt)) {
                periodLiqAndBenefits += ben.totalAmount.coerceAtLeast(0.0)
                periodLiqAndBenefitsCount++
            }
        }

        var periodIndividualReceipts = 0.0
        var periodIndividualReceiptsCount = 0
        payrollReceipts
            .filter {
                it.statusEnum in listOf(PayrollStatus.APPROVED, PayrollStatus.LIQUIDADO) &&
                    !it.periodLabel.startsWith("Liquidación Final", ignoreCase = true)
            }
            .forEach { rec ->
                if (inActiveCycleAndPeriod(rec.createdAt)) {
                    periodIndividualReceipts += rec.netPayable.coerceAtLeast(0.0)
                    periodIndividualReceiptsCount++
                }
            }

        val periodPayrollTotal = roundMoney(
            periodPayrollRuns + periodLiqAndBenefits + periodIndividualReceipts
        )
        val periodPayrollCount = periodPayrollRunsCount + periodLiqAndBenefitsCount + periodIndividualReceiptsCount

        // --- 8. Total Dinero Girado Caja Préstamos (Post-Cutoff) ---
        var periodLoanTransfers = 0.0
        var periodLoanTransfersCount = 0

        // --- 9. Total intereses préstamos (Post-Cutoff) ---
        var periodLoanInterest = 0.0
        var periodLoanInterestCount = 0

        // --- 10. Total capital de cuotas de préstamos abonadas (Post-Cutoff) ---
        var periodLoanCapital = 0.0
        var periodLoanCapitalCount = 0

        loanMovements.forEach { mov ->
            if (!inActiveCycleAndPeriod(mov.createdAt)) return@forEach
            when (mov.movementTypeEnum) {
                HrLoanFundMovementType.FUND_DEPOSIT_CAJA -> {
                    periodLoanTransfers += mov.amount.coerceAtLeast(0.0)
                    periodLoanTransfersCount++
                }
                HrLoanFundMovementType.INTEREST_PAYMENT -> {
                    val interest = if (mov.interestPortion > 0.005) mov.interestPortion else mov.amount
                    periodLoanInterest += interest.coerceAtLeast(0.0)
                    periodLoanInterestCount++
                }
                HrLoanFundMovementType.CAPITAL_PAYMENT,
                HrLoanFundMovementType.LIQUIDATION_RECOVERY -> {
                    val capital = if (mov.capitalPortion > 0.005) mov.capitalPortion else mov.amount
                    periodLoanCapital += capital.coerceAtLeast(0.0)
                    periodLoanCapitalCount++
                    if (mov.interestPortion > 0.005) {
                        periodLoanInterest += mov.interestPortion
                        periodLoanInterestCount++
                    }
                }
                else -> Unit
            }
        }

        // --- 1. Live Authoritative Total Cash in Caja (Efectivo — Post-Cutoff Cycle) ---
        // capitalBancaBalance already reflects:
        //   + Validated CajaInitialFundingInvoices & OWNER_CAPITAL_ALLOCATION
        //   - Approved CASHIER_TO_MANAGEMENT / MGMT_TO_OWNER deliveries
        //   - FUND_DEPOSIT_CAJA transfers, HR Payroll Runs, and Contract Liquidation Caja outflows
        // Adding ONLY post-cutoff net admin collections + post-cutoff petty cash allocations
        // and subtracting ONLY post-cutoff SUPPLY/UTILITY expenses reconciles exact current cash on hand.
        val capitalBase = roundMoney(uiState.systemPrefs.capitalBancaBalance)
        val afterCutoffNetAdminDelta = roundMoney(afterCutoffCollected - afterCutoffAdminOutflow)
        val afterCutoffDirectExpenses = roundMoney(afterCutoffOperational + afterCutoffPurchases)
        val afterCutoffPettyCash = roundMoney(afterCutoffPettyCashHandovers)
        val liveCashInCaja = roundMoney(
            capitalBase + afterCutoffNetAdminDelta + afterCutoffPettyCash - afterCutoffDirectExpenses
        )

        // --- 11. Dinero retenido al Administrador por premios no pagados de sorteos cobrados requeridos al vendedor ---
        // Live custody balance (never drops active obligations due to unrelated Management deliveries).
        val heldInCajaDirectItems = reclaimedPrizes.filter {
            it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA
        }
        val reversalRequestedItems = reclaimedPrizes.filter {
            it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
        }
        val retainedInCajaItems = (heldInCajaDirectItems + reversalRequestedItems)
            .sortedByDescending { it.updatedAt }
        val heldByAdminItems = reclaimedPrizes.filter {
            it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
                it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
        }.sortedByDescending { it.updatedAt }
        val pendingSellerPayItems = reclaimedPrizes.filter {
            it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT
        }

        val heldInCajaDirectAmt = roundMoney(heldInCajaDirectItems.sumOf { it.prizeAmount.coerceAtLeast(0.0) })
        val reversalRequestedAmt = roundMoney(reversalRequestedItems.sumOf { it.prizeAmount.coerceAtLeast(0.0) })
        val retainedInCajaAmt = roundMoney(heldInCajaDirectAmt + reversalRequestedAmt)
        val heldByAdminAmt = roundMoney(heldByAdminItems.sumOf { it.prizeAmount.coerceAtLeast(0.0) })
        val pendingSellerPayAmt = roundMoney(pendingSellerPayItems.sumOf { it.prizeAmount.coerceAtLeast(0.0) })
        val retainedPostCutoffCount = retainedInCajaItems.count { isAfterCutoff(it.updatedAt) }

        val byAdminBreakdown = (retainedInCajaItems + heldByAdminItems)
            .groupBy { it.adminId.ifBlank { it.adminName.ifBlank { "sin_admin" } } }
            .map { (key, list) ->
                val direct = list.filter { it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA }
                val reqRev = list.filter { it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA }
                val inAdmin = list.filter {
                    it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                        it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
                        it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
                }
                val displayName = list.firstOrNull { it.adminName.isNotBlank() }?.adminName ?: "Administrador"
                CajaRetainedPrizeByAdminSummary(
                    adminId = key,
                    adminName = displayName,
                    heldInCajaAmount = roundMoney(direct.sumOf { it.prizeAmount.coerceAtLeast(0.0) }),
                    heldInCajaCount = direct.size,
                    reversalRequestedAmount = roundMoney(reqRev.sumOf { it.prizeAmount.coerceAtLeast(0.0) }),
                    reversalRequestedCount = reqRev.size,
                    heldByAdminPendingCajaAmount = roundMoney(inAdmin.sumOf { it.prizeAmount.coerceAtLeast(0.0) }),
                    heldByAdminPendingCajaCount = inAdmin.size
                )
            }
            .sortedWith(
                compareByDescending<CajaRetainedPrizeByAdminSummary> { it.totalRetainedInCajaAmount }
                    .thenByDescending { it.totalActiveRetainedAmount }
                    .thenBy { it.adminName.lowercase(Locale.ROOT) }
            )

        return CajaDashboardSnapshot(
            period = period,
            hasDeliveryToManagementCutoff = lastDeliveryToManagement != null,
            lastDeliveryToManagementAt = lastDeliveryToManagement?.createdAt,
            lastDeliveryToManagementAmount = roundMoney(lastDeliveryToManagement?.netAmount ?: 0.0),
            lastDeliveryToManagementByName = lastDeliveryToManagement?.fromUserName.orEmpty(),
            lastDeliveryToManagementTypeLabel = lastDeliveryToManagement?.typeEnum?.labelEs.orEmpty(),
            pendingDeliveryToManagementCount = pendingDeliveriesToManagement.size,
            pendingDeliveryToManagementAmount = roundMoney(pendingDeliveriesToManagement.sumOf { it.netAmount }),
            totalCashInCaja = liveCashInCaja,
            capitalBancaBaseBalance = capitalBase,
            afterCutoffNetAdminCashDelta = afterCutoffNetAdminDelta,
            afterCutoffDirectExpensesDelta = afterCutoffDirectExpenses,
            afterCutoffPettyCashAllocationDelta = afterCutoffPettyCash,
            totalCollectedInflow = roundMoney(periodCollected),
            collectedOperationsCount = periodCollectedCount,
            totalOutflowToAdmins = roundMoney(periodAdminOutflow),
            adminOutflowOperationsCount = periodAdminOutflowCount,
            totalAssignedByManagement = roundMoney(periodMgmtAssigned),
            managementFundingCount = periodMgmtCount,
            totalOperationalPayments = roundMoney(periodOperational),
            operationalPaymentsCount = periodOperationalCount,
            totalPurchases = roundMoney(periodPurchases),
            purchasesCount = periodPurchasesCount,
            totalPayrollDisbursements = periodPayrollTotal,
            payrollRunsAmount = roundMoney(periodPayrollRuns),
            payrollLiquidationsAndBenefitsAmount = roundMoney(periodLiqAndBenefits),
            payrollIndividualReceiptsAmount = roundMoney(periodIndividualReceipts),
            payrollDisbursementsCount = periodPayrollCount,
            totalTransferredToLoanFund = roundMoney(periodLoanTransfers),
            loanTransfersCount = periodLoanTransfersCount,
            totalLoanInterestCollected = roundMoney(periodLoanInterest),
            loanInterestPaymentsCount = periodLoanInterestCount,
            totalLoanCapitalInstallmentsPaid = roundMoney(periodLoanCapital),
            loanCapitalPaymentsCount = periodLoanCapitalCount,
            reclaimedRetainedInCajaAmount = retainedInCajaAmt,
            reclaimedRetainedInCajaCount = retainedInCajaItems.size,
            reclaimedHeldInCajaDirectAmount = heldInCajaDirectAmt,
            reclaimedHeldInCajaDirectCount = heldInCajaDirectItems.size,
            reclaimedReversalRequestedAmount = reversalRequestedAmt,
            reclaimedReversalRequestedCount = reversalRequestedItems.size,
            reclaimedHeldByAdminAmount = heldByAdminAmt,
            reclaimedHeldByAdminCount = heldByAdminItems.size,
            reclaimedPendingSellerPaymentAmount = pendingSellerPayAmt,
            reclaimedPendingSellerPaymentCount = pendingSellerPayItems.size,
            reclaimedRetainedPostCutoffCount = retainedPostCutoffCount,
            reclaimedRetainedByAdminBreakdown = byAdminBreakdown,
            reclaimedRetainedInCajaItems = retainedInCajaItems,
            reclaimedHeldByAdminItems = heldByAdminItems,
            loanFundCurrentBalance = roundMoney(uiState.systemPrefs.loanFundBalance),
            benefitsReserveCurrentBalance = roundMoney(uiState.systemPrefs.benefitsReserveBalance),
            pendingAdminCajaInvoicesCount = uiState.pendingCajaConfirmAdminInvoices.size,
            pendingInitialFundingCount = uiState.pendingCajaInitialFundingInvoices.size,
            pendingHrLoanRequestsCount = uiState.pendingCajaLoanFundRequests.size
        )
    }

    fun buildPrintableReportLines(
        snapshot: CajaDashboardSnapshot,
        actorName: String,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): List<String> {
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        fun fmt(v: Double): String = formatNetCurrency("C$", v)
        val cutoffLine = if (snapshot.hasDeliveryToManagementCutoff && snapshot.lastDeliveryToManagementAt != null) {
            "Corte desde Entrega Gerencia: ${df.format(Date(snapshot.lastDeliveryToManagementAt))} (${fmt(snapshot.lastDeliveryToManagementAmount)})"
        } else {
            "Corte: Sin entregas previas a Gerencia"
        }
        return listOf(
            "Fecha/Hora: ${df.format(Date(serverNowMillis))}",
            "Responsable: $actorName",
            "Período: ${snapshot.period.reportTitle}",
            cutoffLine,
            "--------------------------------",
            "TOTAL EFECTIVO EN CAJA: ${fmt(snapshot.totalCashInCaja)}",
            "  Base Capital Banca: ${fmt(snapshot.capitalBancaBaseBalance)}",
            "  Recaudación Neta Post-Corte: ${fmt(snapshot.afterCutoffNetAdminCashDelta)}",
            "  Gastos Directos Post-Corte: -${fmt(snapshot.afterCutoffDirectExpensesDelta)}",
            "--------------------------------",
            "ENTRADAS Y FLUJO ADMINISTRADORES",
            "Dinero Recaudado (${snapshot.collectedOperationsCount}): ${fmt(snapshot.totalCollectedInflow)}",
            "Asignado por Gerencia (${snapshot.managementFundingCount}): ${fmt(snapshot.totalAssignedByManagement)}",
            "Salida a Administradores (${snapshot.adminOutflowOperationsCount}): ${fmt(snapshot.totalOutflowToAdmins)}",
            "--------------------------------",
            "RETENIDO A ADMINS (PREMIOS NO PAGADOS)",
            "Retenido en Caja (${snapshot.reclaimedRetainedInCajaCount}): ${fmt(snapshot.reclaimedRetainedInCajaAmount)}",
            "  En Depto. Caja (${snapshot.reclaimedHeldInCajaDirectCount}): ${fmt(snapshot.reclaimedHeldInCajaDirectAmount)}",
            "  Solic. Reversión (${snapshot.reclaimedReversalRequestedCount}): ${fmt(snapshot.reclaimedReversalRequestedAmount)}",
            "En Poder de Admin (${snapshot.reclaimedHeldByAdminCount}): ${fmt(snapshot.reclaimedHeldByAdminAmount)}",
            "Facturado Pend. Vendedor (${snapshot.reclaimedPendingSellerPaymentCount}): ${fmt(snapshot.reclaimedPendingSellerPaymentAmount)}",
            "--------------------------------",
            "EGRESOS OPERATIVOS Y NOMINA",
            "Pagos Operativos (${snapshot.operationalPaymentsCount}): ${fmt(snapshot.totalOperationalPayments)}",
            "Total Compras (${snapshot.purchasesCount}): ${fmt(snapshot.totalPurchases)}",
            "Desembolso Nómina (${snapshot.payrollDisbursementsCount}): ${fmt(snapshot.totalPayrollDisbursements)}",
            "--------------------------------",
            "CARTERA Y CAJA DE PRESTAMOS",
            "Girado Caja Préstamos (${snapshot.loanTransfersCount}): ${fmt(snapshot.totalTransferredToLoanFund)}",
            "Intereses Préstamos (${snapshot.loanInterestPaymentsCount}): ${fmt(snapshot.totalLoanInterestCollected)}",
            "Capital Cuotas Abonadas (${snapshot.loanCapitalPaymentsCount}): ${fmt(snapshot.totalLoanCapitalInstallmentsPaid)}",
            "Total Recuperado Prést.: ${fmt(snapshot.totalLoanRecovered)}",
            "Saldo Fondo Préstamos: ${fmt(snapshot.loanFundCurrentBalance)}",
            "--------------------------------",
            "Entradas Ciclo: +${fmt(snapshot.totalPeriodInflows)}",
            "Salidas Ciclo: -${fmt(snapshot.totalPeriodOutflows)}",
            "Flujo Neto Ciclo: ${fmt(snapshot.netPeriodCashFlow)}"
        )
    }
}
