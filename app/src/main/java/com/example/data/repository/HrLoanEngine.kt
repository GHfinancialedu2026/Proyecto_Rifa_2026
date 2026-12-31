package com.example.data.repository

import com.example.data.local.ApprovalStatus
import com.example.data.local.BoothEntity
import com.example.data.local.CompensationType
import com.example.data.local.HrLoanFundMovementEntity
import com.example.data.local.HrLoanFundMovementType
import com.example.data.local.InternalLoanEntity
import com.example.data.local.LoanPaymentFrequency
import com.example.data.local.LoanRepaymentMode
import com.example.data.local.PayrollReceiptEntity
import com.example.data.local.RotatorBoothAssignmentEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class LoanInstallmentRow(
    val installmentNumber: Int,
    val dueDateMillis: Long,
    val dueDateLabel: String,
    val paymentTypeLabel: String,
    val capitalAmount: Double,
    val interestAmount: Double,
    val totalDebitAmount: Double,
    val remainingBalanceAfter: Double
)

data class LoanSchedulePreview(
    val principal: Double,
    val interestRatePct: Double,
    val durationPeriods: Int,
    val frequency: LoanPaymentFrequency,
    val repaymentMode: LoanRepaymentMode,
    val installmentCapital: Double,
    val installmentInterest: Double,
    val periodicPayment: Double,
    val totalEstimatedInterest: Double,
    val totalEstimatedRepayment: Double,
    val initialRemainingBalance: Double,
    val installments: List<LoanInstallmentRow> = emptyList()
)

data class CajaToLoanFundDebitReport(
    val folioNumber: String,
    val amountDebited: Double,
    val previousCajaBalance: Double,
    val newCajaBalance: Double,
    val previousLoanFundBalance: Double,
    val newLoanFundBalance: Double,
    val linkedLoanFolio: String = "",
    val beneficiaryName: String = "",
    val actorName: String,
    val actorRole: String,
    val reason: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class LoanCreationResult(
    val loan: InternalLoanEntity,
    val cajaDebitReport: CajaToLoanFundDebitReport? = null
)

enum class LoanPaymentKind(val labelEs: String) {
    PERIODIC_INSTALLMENT("Cuota Periódica"),
    INTEREST_ONLY("Solo Interés"),
    CAPITAL_ONLY("Abono a Capital"),
    FULL_PAYOFF("Saldar Préstamo Total")
}

data class HrLoanFundSummary(
    val currentFundBalance: Double,
    val totalCapitalDisbursed: Double,
    val totalCapitalRecovered: Double,
    val totalInterestCollected: Double,
    val totalCajaDeposits: Double,
    val totalInflows: Double,
    val totalOutflows: Double,
    val activeCount: Int,
    val withoutMovementsCount: Int,
    val settledCount: Int,
    val pendingCount: Int,
    val totalOutstandingBalance: Double
)

data class HrLoanDashboardMetrics(
    val loanFundBalance: Double,
    val totalMoneyInLoans: Double,
    val totalActivePrincipalDisbursed: Double,
    val totalOutstandingWithInterest: Double,
    val totalInterestToGenerate: Double,
    val totalProjectedInterestActive: Double,
    val totalInterestCollected: Double,
    val totalActiveClients: Int,
    val totalHistoricalClients: Int,
    val averageInterestRatePct: Double,
    val minInterestRatePct: Double,
    val maxInterestRatePct: Double,
    val rateSampleCount: Int,
    val activeLoansCount: Int,
    val withoutMovementsCount: Int,
    val settledLoansCount: Int,
    val pendingLoansCount: Int,
    val weeklyCount: Int,
    val biweeklyCount: Int,
    val monthlyCount: Int,
    val amortizedCount: Int,
    val interestOnlyCount: Int,
    val totalInflows: Double,
    val totalOutflows: Double,
    val topActiveLoans: List<InternalLoanEntity>
)

data class SellerLoanDeductionRow(
    val id: String,
    val timestamp: Long,
    val dateLabel: String,
    val periodLabel: String,
    val sourceLabel: String,
    val capitalAmount: Double,
    val interestAmount: Double,
    val totalAmount: Double,
    val statusLabel: String,
    val folioNumber: String = "",
    val actorName: String = "",
    val notes: String = ""
)

data class LoanInstallmentStatusRow(
    val installmentNumber: Int,
    val dueDateMillis: Long,
    val dueDateLabel: String,
    val paidDateLabel: String? = null,
    val amount: Double,
    val capitalAmount: Double,
    val interestAmount: Double,
    val isCancelledPaid: Boolean,
    val statusLabel: String,
    val matchedPayment: SellerLoanDeductionRow? = null
)

data class LoanPaymentReceiptData(
    val receiptFolio: String,
    val loan: InternalLoanEntity,
    val employeeName: String,
    val employeeIdNumber: String,
    val employeeRole: String,
    val paymentKind: LoanPaymentKind,
    val installmentNumber: Int?,
    val totalInstallments: Int,
    val capitalPaid: Double,
    val interestPaid: Double,
    val totalPaid: Double,
    val previousBalance: Double,
    val newRemainingBalance: Double,
    val isLoanCancelledPayoff: Boolean,
    val periodLabel: String,
    val notes: String,
    val hrActorName: String,
    val hrActorRole: String,
    val paidAtMillis: Long = System.currentTimeMillis()
)

data class DailyLoanCollectionRow(
    val loan: InternalLoanEntity,
    val employee: UserEntity?,
    val employeeName: String,
    val employeeRole: UserRole,
    val roleLabel: String,
    val isSellerOrRotator: Boolean,
    val assignedAdminName: String?,
    val assignmentDisplayLabel: String,
    val installmentNumber: Int,
    val totalInstallments: Int,
    val dueDateMillis: Long,
    val dueDateLabel: String,
    val paidDateLabel: String?,
    val amount: Double,
    val capitalAmount: Double,
    val interestAmount: Double,
    val isPaid: Boolean,
    val statusLabel: String
)

data class DailyLoanCollectionSummary(
    val dateKey: String,
    val dateDisplayLabel: String,
    val rows: List<DailyLoanCollectionRow>,
    val totalInstallmentsCount: Int,
    val paidInstallmentsCount: Int,
    val pendingInstallmentsCount: Int,
    val totalAmountDue: Double,
    val paidAmount: Double,
    val pendingAmount: Double
)

data class CommissionLoanDueInstallmentItem(
    val loan: InternalLoanEntity,
    val installmentNumber: Int,
    val totalInstallments: Int,
    val dueDateMillis: Long,
    val dueDateLabel: String,
    val isOverdue: Boolean,
    val amount: Double,
    val capitalAmount: Double,
    val interestAmount: Double
)

data class CommissionLoanDeductionPlan(
    val hasActiveLoans: Boolean = false,
    val allDueOrOverdueInstallments: List<CommissionLoanDueInstallmentItem> = emptyList(),
    val deductedInstallments: List<CommissionLoanDueInstallmentItem> = emptyList(),
    val skippedInstallments: List<CommissionLoanDueInstallmentItem> = emptyList(),
    val totalDueOrOverdueAmount: Double = 0.0,
    val totalDeductedAmount: Double = 0.0,
    val grossCommissionAmount: Double = 0.0,
    val netSellerCommissionAfterLoan: Double = 0.0,
    val summaryDetail: String = "",
    val skippedNotice: String = ""
) {
    val hasDueOrOverdueInstallments: Boolean
        get() = allDueOrOverdueInstallments.isNotEmpty()

    val hasDeductionApplied: Boolean
        get() = totalDeductedAmount > 0.005 && deductedInstallments.isNotEmpty()

    val hasSkippedDueInstallments: Boolean
        get() = skippedInstallments.isNotEmpty()
}

object HrLoanEngine {

    fun computeLoanSchedulePreview(
        principal: Double,
        interestRatePct: Double,
        durationPeriods: Int,
        frequency: LoanPaymentFrequency,
        repaymentMode: LoanRepaymentMode,
        startDateMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): LoanSchedulePreview {
        val safePrincipal = HrManagementEngine.roundMoney(principal.coerceAtLeast(0.0))
        val safeRate = interestRatePct.coerceIn(0.0, 100.0)
        val safePeriods = durationPeriods.coerceIn(1, 60)
        val dueFmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "NI")).apply { this.timeZone = timeZone }

        fun computeDueDateMillis(periodIndex: Int): Long {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startDateMillis }
            when (frequency) {
                LoanPaymentFrequency.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7 * periodIndex)
                LoanPaymentFrequency.BIWEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 15 * periodIndex)
                LoanPaymentFrequency.MONTHLY -> cal.add(Calendar.MONTH, periodIndex)
            }
            return cal.timeInMillis
        }

        return if (repaymentMode == LoanRepaymentMode.INTEREST_ONLY) {
            val periodicInterest = HrManagementEngine.roundMoney(safePrincipal * (safeRate / 100.0))
            val totalEstInterest = HrManagementEngine.roundMoney(periodicInterest * safePeriods)
            val rows = (1..safePeriods).map { idx ->
                val dueMs = computeDueDateMillis(idx)
                val isFinal = idx == safePeriods
                val capAmt = if (isFinal) safePrincipal else 0.0
                val debitAmt = HrManagementEngine.roundMoney(periodicInterest + capAmt)
                val remAfter = if (isFinal) 0.0 else safePrincipal
                LoanInstallmentRow(
                    installmentNumber = idx,
                    dueDateMillis = dueMs,
                    dueDateLabel = dueFmt.format(Date(dueMs)),
                    paymentTypeLabel = if (isFinal) "${frequency.labelEs} (Interés + Capital)" else "${frequency.labelEs} (Solo Interés)",
                    capitalAmount = capAmt,
                    interestAmount = periodicInterest,
                    totalDebitAmount = debitAmt,
                    remainingBalanceAfter = remAfter
                )
            }
            LoanSchedulePreview(
                principal = safePrincipal,
                interestRatePct = safeRate,
                durationPeriods = safePeriods,
                frequency = frequency,
                repaymentMode = repaymentMode,
                installmentCapital = 0.0,
                installmentInterest = periodicInterest,
                periodicPayment = periodicInterest,
                totalEstimatedInterest = totalEstInterest,
                totalEstimatedRepayment = HrManagementEngine.roundMoney(safePrincipal + totalEstInterest),
                initialRemainingBalance = safePrincipal,
                installments = rows
            )
        } else {
            val totalEstInterest = HrManagementEngine.roundMoney(safePrincipal * (safeRate / 100.0))
            val instCapital = HrManagementEngine.roundMoney(safePrincipal / safePeriods)
            val instInterest = HrManagementEngine.roundMoney(totalEstInterest / safePeriods)
            val totalRepay = HrManagementEngine.roundMoney(safePrincipal + totalEstInterest)
            var accCap = 0.0
            var accInt = 0.0
            var runningBalance = totalRepay
            val rows = (1..safePeriods).map { idx ->
                val dueMs = computeDueDateMillis(idx)
                val isFinal = idx == safePeriods
                val capAmt = if (isFinal) HrManagementEngine.roundMoney((safePrincipal - accCap).coerceAtLeast(0.0)) else instCapital
                val intAmt = if (isFinal) HrManagementEngine.roundMoney((totalEstInterest - accInt).coerceAtLeast(0.0)) else instInterest
                accCap = HrManagementEngine.roundMoney(accCap + capAmt)
                accInt = HrManagementEngine.roundMoney(accInt + intAmt)
                val debitAmt = HrManagementEngine.roundMoney(capAmt + intAmt)
                runningBalance = HrManagementEngine.roundMoney((runningBalance - debitAmt).coerceAtLeast(0.0))
                LoanInstallmentRow(
                    installmentNumber = idx,
                    dueDateMillis = dueMs,
                    dueDateLabel = dueFmt.format(Date(dueMs)),
                    paymentTypeLabel = "${frequency.labelEs} (Capital + Interés)",
                    capitalAmount = capAmt,
                    interestAmount = intAmt,
                    totalDebitAmount = debitAmt,
                    remainingBalanceAfter = if (isFinal) 0.0 else runningBalance
                )
            }
            LoanSchedulePreview(
                principal = safePrincipal,
                interestRatePct = safeRate,
                durationPeriods = safePeriods,
                frequency = frequency,
                repaymentMode = repaymentMode,
                installmentCapital = instCapital,
                installmentInterest = instInterest,
                periodicPayment = HrManagementEngine.roundMoney(instCapital + instInterest),
                totalEstimatedInterest = totalEstInterest,
                totalEstimatedRepayment = totalRepay,
                initialRemainingBalance = totalRepay,
                installments = rows
            )
        }
    }

    fun computeFundSummary(
        loans: List<InternalLoanEntity>,
        movements: List<HrLoanFundMovementEntity>,
        currentFundBalance: Double
    ): HrLoanFundSummary {
        val disbursedMovs = movements.filter { it.movementTypeEnum == HrLoanFundMovementType.LOAN_DISBURSEMENT }
        val capitalDisbursedFromMovs = disbursedMovs.sumOf { it.amount }
        val approvedLoansPrincipal = loans.filter { it.statusEnum == ApprovalStatus.APPROVED }.sumOf { it.principalAmount }
        val totalCapitalDisbursed = HrManagementEngine.roundMoney(
            maxOf(capitalDisbursedFromMovs, approvedLoansPrincipal)
        )

        val capitalRecoveredFromMovs = movements
            .filter {
                it.movementTypeEnum == HrLoanFundMovementType.CAPITAL_PAYMENT ||
                    it.movementTypeEnum == HrLoanFundMovementType.LIQUIDATION_RECOVERY
            }
            .sumOf { if (it.capitalPortion > 0.0) it.capitalPortion else it.amount }
        val capitalRecoveredFromLoans = loans.sumOf { it.totalCapitalPaid }
        val totalCapitalRecovered = HrManagementEngine.roundMoney(
            maxOf(capitalRecoveredFromMovs, capitalRecoveredFromLoans)
        )

        val interestFromMovs = movements
            .filter { it.movementTypeEnum == HrLoanFundMovementType.INTEREST_PAYMENT || it.interestPortion > 0.0 }
            .sumOf { if (it.interestPortion > 0.0) it.interestPortion else it.amount }
        val interestFromLoans = loans.sumOf { it.totalInterestPaid }
        val totalInterestCollected = HrManagementEngine.roundMoney(
            maxOf(interestFromMovs, interestFromLoans)
        )

        val totalCajaDeposits = HrManagementEngine.roundMoney(
            movements.filter { it.movementTypeEnum == HrLoanFundMovementType.FUND_DEPOSIT_CAJA }
                .sumOf { it.amount }
        )

        val totalInflows = HrManagementEngine.roundMoney(
            totalCapitalRecovered + totalInterestCollected + totalCajaDeposits
        )
        val totalOutflows = totalCapitalDisbursed

        val activeLoans = loans.filter { it.isActiveOutstanding }
        val withoutMovs = loans.filter { it.isWithoutMovements }
        val settledLoans = loans.filter { it.isSettled }
        val pendingLoans = loans.filter { it.statusEnum == ApprovalStatus.LOCKED_PENDING }

        return HrLoanFundSummary(
            currentFundBalance = HrManagementEngine.roundMoney(currentFundBalance),
            totalCapitalDisbursed = totalCapitalDisbursed,
            totalCapitalRecovered = totalCapitalRecovered,
            totalInterestCollected = totalInterestCollected,
            totalCajaDeposits = totalCajaDeposits,
            totalInflows = totalInflows,
            totalOutflows = totalOutflows,
            activeCount = activeLoans.size,
            withoutMovementsCount = withoutMovs.size,
            settledCount = settledLoans.size,
            pendingCount = pendingLoans.size,
            totalOutstandingBalance = HrManagementEngine.roundMoney(activeLoans.sumOf { it.remainingBalance })
        )
    }

    fun computeDashboardMetrics(
        loans: List<InternalLoanEntity>,
        movements: List<HrLoanFundMovementEntity>,
        currentFundBalance: Double
    ): HrLoanDashboardMetrics {
        val summary = computeFundSummary(
            loans = loans,
            movements = movements,
            currentFundBalance = currentFundBalance
        )
        val approvedLoans = loans.filter { it.statusEnum == ApprovalStatus.APPROVED }
        val activeLoans = loans.filter { it.isActiveOutstanding }

        // Active principal still placed in loans (without double-counting interest)
        val totalMoneyInLoans = HrManagementEngine.roundMoney(
            activeLoans.sumOf { loan ->
                (loan.principalAmount - loan.totalCapitalPaid).coerceAtLeast(0.0)
            }
        )
        val totalActivePrincipalDisbursed = HrManagementEngine.roundMoney(
            activeLoans.sumOf { it.principalAmount }
        )

        // Scheduled & remaining interest to generate across active loans
        var projectedActiveInterest = 0.0
        var remainingInterestToGenerate = 0.0
        activeLoans.forEach { loan ->
            val periods = loan.effectiveDurationPeriods
            val scheduledInterest = if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                HrManagementEngine.roundMoney(loan.principalAmount * (loan.interestRatePct / 100.0) * periods)
            } else {
                HrManagementEngine.roundMoney(loan.principalAmount * (loan.interestRatePct / 100.0))
            }
            projectedActiveInterest += scheduledInterest
            remainingInterestToGenerate += (scheduledInterest - loan.totalInterestPaid).coerceAtLeast(0.0)
        }

        val activeClientIds = activeLoans.map { it.employeeId }.distinct()
        val historicalClientIds = approvedLoans.map { it.employeeId }.distinct()

        val rateSample = activeLoans.ifEmpty { approvedLoans }
        val avgRate = if (rateSample.isEmpty()) 0.0 else HrManagementEngine.roundMoney(rateSample.map { it.interestRatePct }.average())
        val minRate = rateSample.minOfOrNull { it.interestRatePct } ?: 0.0
        val maxRate = rateSample.maxOfOrNull { it.interestRatePct } ?: 0.0

        return HrLoanDashboardMetrics(
            loanFundBalance = summary.currentFundBalance,
            totalMoneyInLoans = totalMoneyInLoans,
            totalActivePrincipalDisbursed = totalActivePrincipalDisbursed,
            totalOutstandingWithInterest = summary.totalOutstandingBalance,
            totalInterestToGenerate = HrManagementEngine.roundMoney(remainingInterestToGenerate),
            totalProjectedInterestActive = HrManagementEngine.roundMoney(projectedActiveInterest),
            totalInterestCollected = summary.totalInterestCollected,
            totalActiveClients = activeClientIds.size,
            totalHistoricalClients = historicalClientIds.size,
            averageInterestRatePct = avgRate,
            minInterestRatePct = minRate,
            maxInterestRatePct = maxRate,
            rateSampleCount = rateSample.size,
            activeLoansCount = summary.activeCount,
            withoutMovementsCount = summary.withoutMovementsCount,
            settledLoansCount = summary.settledCount,
            pendingLoansCount = summary.pendingCount,
            weeklyCount = activeLoans.count { it.frequencyEnum == LoanPaymentFrequency.WEEKLY },
            biweeklyCount = activeLoans.count { it.frequencyEnum == LoanPaymentFrequency.BIWEEKLY },
            monthlyCount = activeLoans.count { it.frequencyEnum == LoanPaymentFrequency.MONTHLY },
            amortizedCount = activeLoans.count { it.repaymentModeEnum == LoanRepaymentMode.AMORTIZED },
            interestOnlyCount = activeLoans.count { it.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY },
            totalInflows = summary.totalInflows,
            totalOutflows = summary.totalOutflows,
            topActiveLoans = activeLoans.sortedByDescending { it.remainingBalance }.take(5)
        )
    }

    fun buildSellerDeductionRows(
        loan: InternalLoanEntity,
        receipts: List<PayrollReceiptEntity>,
        movements: List<HrLoanFundMovementEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<SellerLoanDeductionRow> {
        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val rows = mutableListOf<SellerLoanDeductionRow>()

        // 1. Direct loan movements (payroll run deductions, manual payments, liquidation recovery)
        val loanMovements = movements.filter { mov ->
            mov.loanId == loan.id && (
                mov.movementTypeEnum == HrLoanFundMovementType.CAPITAL_PAYMENT ||
                    mov.movementTypeEnum == HrLoanFundMovementType.INTEREST_PAYMENT ||
                    mov.movementTypeEnum == HrLoanFundMovementType.LIQUIDATION_RECOVERY
                )
        }
        // Group split capital+interest movements sharing the same folioNumber into a single clean period row
        val groupedByFolio = loanMovements.groupBy { it.folioNumber.ifBlank { it.id } }
        groupedByFolio.forEach { (folioKey, group) ->
            val first = group.first()
            val cap = HrManagementEngine.roundMoney(
                group.sumOf {
                    when {
                        it.capitalPortion > 0.0 -> it.capitalPortion
                        it.movementTypeEnum == HrLoanFundMovementType.CAPITAL_PAYMENT ||
                            it.movementTypeEnum == HrLoanFundMovementType.LIQUIDATION_RECOVERY -> it.amount
                        else -> 0.0
                    }
                }
            )
            val intr = HrManagementEngine.roundMoney(
                group.sumOf {
                    when {
                        it.interestPortion > 0.0 -> it.interestPortion
                        it.movementTypeEnum == HrLoanFundMovementType.INTEREST_PAYMENT -> it.amount
                        else -> 0.0
                    }
                }
            )
            val total = HrManagementEngine.roundMoney(cap + intr)
            if (total > 0.005) {
                val periodLbl = first.periodLabel.ifBlank {
                    when {
                        first.notes.contains("Nómina", ignoreCase = true) -> first.notes.take(42)
                        first.movementTypeEnum == HrLoanFundMovementType.LIQUIDATION_RECOVERY -> "Liquidación de Contrato"
                        else -> "Pago ${loan.frequencyEnum.labelEs}"
                    }
                }
                val sourceLbl = when {
                    first.notes.contains("Nómina", ignoreCase = true) || first.notes.contains("Recibo", ignoreCase = true) -> "Deducción Planilla"
                    first.movementTypeEnum == HrLoanFundMovementType.LIQUIDATION_RECOVERY -> "Liquidación"
                    else -> "Abono Registrado"
                }
                rows.add(
                    SellerLoanDeductionRow(
                        id = "mov_$folioKey",
                        timestamp = first.createdAt,
                        dateLabel = dateFmt.format(Date(first.createdAt)),
                        periodLabel = periodLbl,
                        sourceLabel = sourceLbl,
                        capitalAmount = cap,
                        interestAmount = intr,
                        totalAmount = total,
                        statusLabel = "Aplicado",
                        folioNumber = first.folioNumber.ifBlank { folioKey },
                        actorName = first.actorName,
                        notes = first.notes
                    )
                )
            }
        }

        // 2. Payroll receipts for this employee with loan deductions not already mirrored by movement notes
        val empReceipts = receipts.filter { r ->
            r.tenantId == loan.tenantId &&
                r.employeeId == loan.employeeId &&
                r.createdAt >= (loan.createdAt - 60_000L) &&
                (r.loanCapitalDeduction + r.loanInterestDeduction) > 0.005
        }
        empReceipts.forEach { rec ->
            val alreadyMirrored = loanMovements.any { m ->
                m.notes.contains(rec.id.take(8), ignoreCase = true) ||
                    (m.periodLabel.equals(rec.periodLabel, ignoreCase = true) && kotlin.math.abs(m.createdAt - rec.createdAt) < 120_000L)
            }
            if (!alreadyMirrored) {
                rows.add(
                    SellerLoanDeductionRow(
                        id = "rec_${rec.id}",
                        timestamp = rec.createdAt,
                        dateLabel = dateFmt.format(Date(rec.createdAt)),
                        periodLabel = rec.periodLabel.ifBlank { "Recibo ${loan.frequencyEnum.labelEs}" },
                        sourceLabel = "Recibo Nómina",
                        capitalAmount = HrManagementEngine.roundMoney(rec.loanCapitalDeduction),
                        interestAmount = HrManagementEngine.roundMoney(rec.loanInterestDeduction),
                        totalAmount = HrManagementEngine.roundMoney(rec.loanCapitalDeduction + rec.loanInterestDeduction),
                        statusLabel = rec.statusEnum.labelEs,
                        folioNumber = "NOM-${rec.id.take(6).uppercase()}",
                        actorName = "",
                        notes = "Deducción aplicada en recibo de nómina"
                    )
                )
            }
        }

        return rows.sortedByDescending { it.timestamp }
    }

    /**
     * Builds the complete per-installment status list (# Cuota, Fecha, Cantidad, Estado: Cancelado / Pendiente)
     * for a loan's Account Statement, chronologically pairing paid installments with recorded payments.
     */
    fun buildLoanInstallmentStatusRows(
        loan: InternalLoanEntity,
        movements: List<HrLoanFundMovementEntity>,
        receipts: List<PayrollReceiptEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<LoanInstallmentStatusRow> {
        val schedule = computeLoanSchedulePreview(
            principal = loan.principalAmount,
            interestRatePct = loan.interestRatePct,
            durationPeriods = loan.effectiveDurationPeriods,
            frequency = loan.frequencyEnum,
            repaymentMode = loan.repaymentModeEnum,
            startDateMillis = loan.createdAt,
            timeZone = timeZone
        )
        val chronologicalPayments = buildSellerDeductionRows(loan, receipts, movements, timeZone)
            .sortedBy { it.timestamp }
        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val settledDateLabel = loan.lastPaymentAt?.takeIf { it > 0L }?.let { dateFmt.format(Date(it)) }

        if (loan.isSettled) {
            return schedule.installments.mapIndexed { idx, inst ->
                val matched = chronologicalPayments.getOrNull(idx) ?: chronologicalPayments.lastOrNull()
                LoanInstallmentStatusRow(
                    installmentNumber = inst.installmentNumber,
                    dueDateMillis = inst.dueDateMillis,
                    dueDateLabel = inst.dueDateLabel,
                    paidDateLabel = matched?.dateLabel ?: settledDateLabel,
                    amount = inst.totalDebitAmount,
                    capitalAmount = inst.capitalAmount,
                    interestAmount = inst.interestAmount,
                    isCancelledPaid = true,
                    statusLabel = "Cancelado",
                    matchedPayment = matched
                )
            }
        }

        if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
            var remainingInterestPool = HrManagementEngine.roundMoney(loan.totalInterestPaid)
            val interestPayments = chronologicalPayments.filter { it.interestAmount > 0.005 }
            var paymentCursor = 0
            return schedule.installments.mapIndexed { idx, inst ->
                val isFinal = idx == schedule.installments.lastIndex
                val paid = if (isFinal) {
                    loan.isSettled
                } else {
                    val threshold = inst.interestAmount.coerceAtLeast(0.01)
                    if (remainingInterestPool + 0.01 >= threshold) {
                        remainingInterestPool = HrManagementEngine.roundMoney((remainingInterestPool - threshold).coerceAtLeast(0.0))
                        true
                    } else {
                        false
                    }
                }
                val matched = if (paid) {
                    val hit = interestPayments.getOrNull(paymentCursor) ?: chronologicalPayments.getOrNull(idx)
                    paymentCursor++
                    hit
                } else null
                LoanInstallmentStatusRow(
                    installmentNumber = inst.installmentNumber,
                    dueDateMillis = inst.dueDateMillis,
                    dueDateLabel = inst.dueDateLabel,
                    paidDateLabel = matched?.dateLabel,
                    amount = inst.totalDebitAmount,
                    capitalAmount = inst.capitalAmount,
                    interestAmount = inst.interestAmount,
                    isCancelledPaid = paid,
                    statusLabel = if (paid) "Cancelado" else "Pendiente",
                    matchedPayment = matched
                )
            }
        } else {
            var remainingPaidPool = HrManagementEngine.roundMoney(loan.totalCapitalPaid + loan.totalInterestPaid)
            return schedule.installments.mapIndexed { idx, inst ->
                val threshold = inst.totalDebitAmount.coerceAtLeast(0.01)
                val paid = if (remainingPaidPool + 0.01 >= threshold) {
                    remainingPaidPool = HrManagementEngine.roundMoney((remainingPaidPool - threshold).coerceAtLeast(0.0))
                    true
                } else {
                    false
                }
                val matched = if (paid) {
                    chronologicalPayments.getOrNull(idx) ?: chronologicalPayments.lastOrNull()
                } else null
                LoanInstallmentStatusRow(
                    installmentNumber = inst.installmentNumber,
                    dueDateMillis = inst.dueDateMillis,
                    dueDateLabel = inst.dueDateLabel,
                    paidDateLabel = matched?.dateLabel,
                    amount = inst.totalDebitAmount,
                    capitalAmount = inst.capitalAmount,
                    interestAmount = inst.interestAmount,
                    isCancelledPaid = paid,
                    statusLabel = if (paid) "Cancelado" else "Pendiente",
                    matchedPayment = matched
                )
            }
        }
    }

    /**
     * Reconstructs a printable [LoanPaymentReceiptData] for a previously paid installment row
     * or for a settled loan's final cancellation certificate.
     */
    fun buildReceiptDataForInstallment(
        loan: InternalLoanEntity,
        employee: UserEntity?,
        installment: LoanInstallmentStatusRow,
        fallbackActorName: String,
        fallbackActorRole: String
    ): LoanPaymentReceiptData {
        val payment = installment.matchedPayment
        val cap = payment?.capitalAmount ?: installment.capitalAmount
        val intr = payment?.interestAmount ?: installment.interestAmount
        val tot = payment?.totalAmount ?: installment.amount
        val isFinalPayoff = loan.isSettled && installment.installmentNumber == loan.effectiveDurationPeriods
        return LoanPaymentReceiptData(
            receiptFolio = payment?.folioNumber?.ifBlank { "${loan.displayFolio}-C${installment.installmentNumber}" }
                ?: "${loan.displayFolio}-C${installment.installmentNumber}",
            loan = loan,
            employeeName = loan.employeeName,
            employeeIdNumber = employee?.idNumber.orEmpty(),
            employeeRole = employee?.roleEnum?.labelEs.orEmpty(),
            paymentKind = if (isFinalPayoff) LoanPaymentKind.FULL_PAYOFF else LoanPaymentKind.PERIODIC_INSTALLMENT,
            installmentNumber = installment.installmentNumber,
            totalInstallments = loan.effectiveDurationPeriods,
            capitalPaid = HrManagementEngine.roundMoney(cap),
            interestPaid = HrManagementEngine.roundMoney(intr),
            totalPaid = HrManagementEngine.roundMoney(tot),
            previousBalance = HrManagementEngine.roundMoney(loan.remainingBalance + tot),
            newRemainingBalance = loan.remainingBalance,
            isLoanCancelledPayoff = isFinalPayoff,
            periodLabel = payment?.periodLabel?.ifBlank { "Cuota #${installment.installmentNumber} (${installment.dueDateLabel})" }
                ?: "Cuota #${installment.installmentNumber} (${installment.dueDateLabel})",
            notes = payment?.notes.orEmpty(),
            hrActorName = payment?.actorName?.ifBlank { fallbackActorName } ?: fallbackActorName,
            hrActorRole = fallbackActorRole,
            paidAtMillis = payment?.timestamp ?: loan.lastPaymentAt?.takeIf { it > 0L } ?: loan.createdAt
        )
    }

    fun buildCancellationReceiptDataForSettledLoan(
        loan: InternalLoanEntity,
        employee: UserEntity?,
        movements: List<HrLoanFundMovementEntity>,
        receipts: List<PayrollReceiptEntity>,
        fallbackActorName: String,
        fallbackActorRole: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): LoanPaymentReceiptData {
        val lastPayment = buildSellerDeductionRows(loan, receipts, movements, timeZone).firstOrNull()
        val lastTotal = lastPayment?.totalAmount ?: HrManagementEngine.roundMoney(loan.totalCapitalPaid + loan.totalInterestPaid)
        return LoanPaymentReceiptData(
            receiptFolio = lastPayment?.folioNumber?.ifBlank { "CANC-${loan.displayFolio}" } ?: "CANC-${loan.displayFolio}",
            loan = loan,
            employeeName = loan.employeeName,
            employeeIdNumber = employee?.idNumber.orEmpty(),
            employeeRole = employee?.roleEnum?.labelEs.orEmpty(),
            paymentKind = LoanPaymentKind.FULL_PAYOFF,
            installmentNumber = loan.effectiveDurationPeriods,
            totalInstallments = loan.effectiveDurationPeriods,
            capitalPaid = lastPayment?.capitalAmount ?: loan.totalCapitalPaid,
            interestPaid = lastPayment?.interestAmount ?: loan.totalInterestPaid,
            totalPaid = lastTotal,
            previousBalance = lastTotal,
            newRemainingBalance = 0.0,
            isLoanCancelledPayoff = true,
            periodLabel = lastPayment?.periodLabel?.ifBlank { "Cancelación Total del Préstamo" } ?: "Cancelación Total del Préstamo",
            notes = lastPayment?.notes?.ifBlank { "Préstamo cancelado en su totalidad sin saldo pendiente." }
                ?: "Préstamo cancelado en su totalidad sin saldo pendiente.",
            hrActorName = lastPayment?.actorName?.ifBlank { fallbackActorName } ?: fallbackActorName,
            hrActorRole = fallbackActorRole,
            paidAtMillis = lastPayment?.timestamp ?: loan.lastPaymentAt?.takeIf { it > 0L } ?: loan.createdAt
        )
    }

    /**
     * Builds the official physical Loan Disbursement Receipt with dual signature lines
     * (Beneficiary Employee + Human Resources Manager) upon granting/creating a loan.
     */
    fun buildLoanDisbursementReceiptLines(
        loan: InternalLoanEntity,
        employee: UserEntity?,
        hrActorName: String,
        hrActorRole: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val schedule = computeLoanSchedulePreview(
            principal = loan.principalAmount,
            interestRatePct = loan.interestRatePct,
            durationPeriods = loan.effectiveDurationPeriods,
            frequency = loan.frequencyEnum,
            repaymentMode = loan.repaymentModeEnum,
            startDateMillis = loan.createdAt,
            timeZone = timeZone
        )
        return buildList {
            add("RECIBIDO OFICIAL DE PRÉSTAMO INTERNO")
            add("CONSTANCIA FÍSICA DE OTORGAMIENTO")
            add("FOLIO PRÉSTAMO: ${loan.displayFolio}")
            add("FECHA / HORA:   ${dateTimeFmt.format(Date(loan.createdAt))}")
            add("--------------------------------")
            add("DATOS DEL BENEFICIARIO:")
            add("  Nombre: ${loan.employeeName}")
            if (employee != null) {
                if (employee.idNumber.isNotBlank()) add("  Cédula: ${employee.idNumber}")
                add("  Cargo:  ${employee.roleEnum.labelEs} (@${employee.username})")
            }
            add("--------------------------------")
            add("DETALLE DEL PRÉSTAMO OTORGADO:")
            add("  Monto Entregado (Capital): ${formatNetCurrency("C$", loan.principalAmount)}")
            add("  Tasa de Interés:           ${"%.2f".format(Locale.US, loan.interestRatePct)}%")
            add("  Total Intereses Estimados: ${formatNetCurrency("C$", schedule.totalEstimatedInterest)}")
            add("  Total General a Pagar:     ${formatNetCurrency("C$", schedule.totalEstimatedRepayment)}")
            add("  Cantidad de Cuotas:        ${schedule.durationPeriods} (${loan.frequencyEnum.labelEs})")
            add("  Monto por Cuota:           ${formatNetCurrency("C$", loan.periodicDeductionAmount)}")
            add("  Modalidad:                 ${loan.repaymentModeEnum.shortLabelEs}")
            if (schedule.installments.isNotEmpty()) {
                add("  Primera Cuota:             ${schedule.installments.first().dueDateLabel}")
                add("  Última Cuota:              ${schedule.installments.last().dueDateLabel}")
            }
            if (loan.notes.isNotBlank()) {
                add("  Observaciones:             ${loan.notes}")
            }
            add("--------------------------------")
            add("CALENDARIO DE CUOTAS ACORDADO:")
            schedule.installments.forEach { row ->
                add("  #${row.installmentNumber} | ${row.dueDateLabel} | ${formatNetCurrency("C$", row.totalDebitAmount)} | Pendiente")
            }
            add("================================")
            add("DECLARACIÓN DE RECIBIDO CONFORME:")
            add("Yo, ${loan.employeeName}, declaro haber recibido a")
            add("entera satisfacción la suma de ${formatNetCurrency("C$", loan.principalAmount)}")
            add("en concepto de préstamo interno, aceptando las")
            add("cuotas, fechas y deducciones pactadas arriba.")
            add(" ")
            add(" ")
            add("____________________________________")
            add("FIRMA DEL COLABORADOR / BENEFICIARIO")
            add("Nombre: ${loan.employeeName}")
            if (!employee?.idNumber.isNullOrBlank()) {
                add("Cédula: ${employee?.idNumber}")
            }
            add(" ")
            add(" ")
            add("____________________________________")
            add("FIRMA ENCARGADO DE RECURSOS HUMANOS")
            add("Nombre: ${hrActorName.ifBlank { "Encargado RRHH" }}")
            if (hrActorRole.isNotBlank()) {
                add("Cargo:  $hrActorRole")
            }
            add("================================")
        }
    }

    /**
     * Builds either an Installment Payment Receipt OR a Full Loan Cancellation Certificate
     * with dual signature lines (Beneficiary + Human Resources Manager).
     */
    fun buildLoanPaymentReceiptLines(
        receipt: LoanPaymentReceiptData,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val isCancel = receipt.isLoanCancelledPayoff
        return buildList {
            if (isCancel) {
                add("CONSTANCIA Y RECIBO DE CANCELACIÓN")
                add("FINIQUITO TOTAL DE PRÉSTAMO INTERNO")
            } else {
                add("RECIBO OFICIAL DE PAGO DE CUOTA")
                add("DEPARTAMENTO DE PRÉSTAMOS RRHH")
            }
            add("FOLIO RECIBO:   ${receipt.receiptFolio}")
            add("FOLIO PRÉSTAMO: ${receipt.loan.displayFolio}")
            add("FECHA / HORA:   ${dateTimeFmt.format(Date(receipt.paidAtMillis))}")
            add("--------------------------------")
            add("COLABORADOR:    ${receipt.employeeName}")
            if (receipt.employeeIdNumber.isNotBlank()) {
                add("CÉDULA:         ${receipt.employeeIdNumber}")
            }
            if (receipt.employeeRole.isNotBlank()) {
                add("CARGO:          ${receipt.employeeRole}")
            }
            add("--------------------------------")
            if (isCancel) {
                add("TIPO DE OPERACIÓN: CANCELACIÓN TOTAL")
                add("CAPITAL ORIGINAL:  ${formatNetCurrency("C$", receipt.loan.principalAmount)}")
                add("TOTAL CAP. PAGADO: ${formatNetCurrency("C$", receipt.loan.totalCapitalPaid)}")
                add("TOTAL INT. PAGADO: ${formatNetCurrency("C$", receipt.loan.totalInterestPaid)}")
                add("PAGO FINAL APLIC.: ${formatNetCurrency("C$", receipt.totalPaid)}")
                add("  (Capital: ${formatNetCurrency("C$", receipt.capitalPaid)} + Interés: ${formatNetCurrency("C$", receipt.interestPaid)})")
                add("================================")
                add("ESTADO PRÉSTAMO:   SALDADO / CANCELADO")
                add("SALDO FINAL:       C$ 0.00")
                add("================================")
                add("CERTIFICACIÓN DE SOLVENCIA:")
                add("Se hace constar que el colaborador ha cancelado")
                add("el 100% del capital e intereses del préstamo")
                add("${receipt.loan.displayFolio}, quedando totalmente solvente.")
            } else {
                val cuotaTxt = if (receipt.installmentNumber != null) {
                    "Cuota #${receipt.installmentNumber} de ${receipt.totalInstallments}"
                } else {
                    receipt.paymentKind.labelEs
                }
                add("CONCEPTO:          $cuotaTxt")
                add("PERIODO:           ${receipt.periodLabel}")
                add("MODALIDAD PAGO:    ${receipt.paymentKind.labelEs}")
                add("--------------------------------")
                add("ABONO A CAPITAL:   ${formatNetCurrency("C$", receipt.capitalPaid)}")
                add("INTERESES PAGADOS: ${formatNetCurrency("C$", receipt.interestPaid)}")
                add("================================")
                add("TOTAL RECIBIDO:    ${formatNetCurrency("C$", receipt.totalPaid)}")
                add("================================")
                add("SALDO ANTERIOR:    ${formatNetCurrency("C$", receipt.previousBalance)}")
                add("SALDO PENDIENTE:   ${formatNetCurrency("C$", receipt.newRemainingBalance)}")
            }
            if (receipt.notes.isNotBlank()) {
                add("NOTAS: ${receipt.notes}")
            }
            add(" ")
            add(" ")
            add("____________________________________")
            add("FIRMA DEL COLABORADOR")
            add("Nombre: ${receipt.employeeName}")
            add(" ")
            add(" ")
            add("____________________________________")
            add("FIRMA ENCARGADO DE RECURSOS HUMANOS")
            add("Nombre: ${receipt.hrActorName.ifBlank { "Encargado RRHH" }}")
            if (receipt.hrActorRole.isNotBlank()) {
                add("Cargo:  ${receipt.hrActorRole}")
            }
            add("================================")
        }
    }

    fun buildLoanStatementReportLines(
        loan: InternalLoanEntity,
        employee: UserEntity?,
        movements: List<HrLoanFundMovementEntity>,
        receipts: List<PayrollReceiptEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val deductionRows = buildSellerDeductionRows(loan, receipts, movements, timeZone)
        val statusText = when {
            loan.isSettled -> "SALDADO"
            loan.isWithoutMovements -> "ACTIVO (SIN MOVIMIENTOS)"
            loan.isActiveOutstanding -> "ACTIVO (CON MOVIMIENTOS)"
            else -> loan.statusEnum.labelEs.uppercase()
        }
        return buildList {
            add("ESTADO DE CUENTA DE PRÉSTAMO INTERNO")
            add("FOLIO: ${loan.displayFolio}")
            add("ESTADO: $statusText")
            add("FECHA OTORGAMIENTO: ${dateFmt.format(Date(loan.createdAt))}")
            add("--------------------------------")
            add("COLABORADOR: ${loan.employeeName}")
            if (employee != null) {
                add("CARGO: ${employee.roleEnum.labelEs} • @${employee.username}")
                if (employee.idNumber.isNotBlank()) add("CÉDULA: ${employee.idNumber}")
            }
            add("--------------------------------")
            add("CONDICIONES DEL PRÉSTAMO:")
            add("  Capital otorgado: ${formatNetCurrency("C$", loan.principalAmount)}")
            add("  Tasa de interés: ${"%.2f".format(Locale.US, loan.interestRatePct)}%")
            add("  Frecuencia de pago: ${loan.frequencyEnum.labelEs}")
            add("  Duración: ${loan.effectiveDurationPeriods} periodos (${loan.frequencyEnum.labelEs})")
            add("  Modalidad: ${loan.repaymentModeEnum.shortLabelEs}")
            add("  Cuota periódica: ${formatNetCurrency("C$", loan.periodicDeductionAmount)}")
            if (loan.repaymentModeEnum == LoanRepaymentMode.AMORTIZED) {
                add("    (Capital: ${formatNetCurrency("C$", loan.installmentCapital)} + Interés: ${formatNetCurrency("C$", loan.installmentInterest)})")
            } else {
                add("    (Solo interés periódico: ${formatNetCurrency("C$", loan.installmentInterest)})")
            }
            add("--------------------------------")
            add("RESUMEN FINANCIERO:")
            add("  Total Capital Abonado: ${formatNetCurrency("C$", loan.totalCapitalPaid)}")
            add("  Total Intereses Pagados: ${formatNetCurrency("C$", loan.totalInterestPaid)}")
            add("  Total Recaudado: ${formatNetCurrency("C$", loan.totalCapitalPaid + loan.totalInterestPaid)}")
            add("================================")
            add("SALDO PENDIENTE ACTUAL: ${formatNetCurrency("C$", loan.remainingBalance)}")
            add("================================")
            val installmentStatusRows = buildLoanInstallmentStatusRows(loan, movements, receipts, timeZone)
            val paidCount = installmentStatusRows.count { it.isCancelledPaid }
            add("DETALLE DE CUOTAS ($paidCount/${installmentStatusRows.size} CANCELADAS):")
            add("# | FECHA | CANTIDAD | ESTADO")
            installmentStatusRows.forEach { inst ->
                val dateCol = inst.paidDateLabel?.let { "${inst.dueDateLabel} (Pag. $it)" } ?: inst.dueDateLabel
                add("Cuota #${inst.installmentNumber} | $dateCol | ${formatNetCurrency("C$", inst.amount)} | ${inst.statusLabel.uppercase()}")
            }
            add("--------------------------------")
            if (deductionRows.isEmpty()) {
                add("HISTORIAL DE PAGOS Y DEDUCCIONES:")
                add("  Sin abonos ni deducciones registradas hasta la fecha.")
            } else {
                add("HISTORIAL DE PAGOS Y DEDUCCIONES (${deductionRows.size}):")
                deductionRows.forEach { row ->
                    add("${row.dateLabel} | ${row.periodLabel}")
                    add("  ${row.sourceLabel}: Cap ${formatNetCurrency("C$", row.capitalAmount)} + Int ${formatNetCurrency("C$", row.interestAmount)} = ${formatNetCurrency("C$", row.totalAmount)}")
                }
            }
            if (loan.notes.isNotBlank()) {
                add("--------------------------------")
                add("NOTAS: ${loan.notes}")
            }
            add("--------------------------------")
            add("Firma Colaborador: ___________________")
            add("Firma RRHH / Admin: __________________")
        }
    }

    fun buildCajaDebitReportLines(
        report: CajaToLoanFundDebitReport,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
        return buildList {
            add("REPORTE DE DÉBITO DE FINANZAS DE CAJA")
            add("DESTINO: ADMINISTRACIÓN DE PRÉSTAMOS RRHH")
            add("FOLIO COMPROBANTE: ${report.folioNumber}")
            add("FECHA / HORA: ${dateFmt.format(Date(report.createdAt))}")
            add("--------------------------------")
            add("EJECUTADO POR: ${report.actorName} (${report.actorRole})")
            if (report.linkedLoanFolio.isNotBlank()) {
                add("PRÉSTAMO ASOCIADO: ${report.linkedLoanFolio}")
            }
            if (report.beneficiaryName.isNotBlank()) {
                add("BENEFICIARIO: ${report.beneficiaryName}")
            }
            add("CONCEPTO: ${report.reason}")
            add("================================")
            add("MONTO DEBITADO DE CAJA: ${formatNetCurrency("C$", report.amountDebited)}")
            add("================================")
            add("DETALLE DE SALDOS:")
            add("  Caja (Capital Banca) Anterior: ${formatNetCurrency("C$", report.previousCajaBalance)}")
            add("  Caja (Capital Banca) Nuevo:    ${formatNetCurrency("C$", report.newCajaBalance)}")
            add("  Fondo Préstamos Anterior:      ${formatNetCurrency("C$", report.previousLoanFundBalance)}")
            add("  Fondo Préstamos Nuevo:         ${formatNetCurrency("C$", report.newLoanFundBalance)}")
            add("--------------------------------")
            add("Autorizado Finanzas / Caja: ____________")
            add("Recibido RRHH Préstamos:    ____________")
        }
    }

    fun buildLoanPettyCashLedgerReportLines(
        movements: List<HrLoanFundMovementEntity>,
        currentBalance: Double,
        startDateKey: String,
        endDateKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dateFmt = SimpleDateFormat("dd/MM/yy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val totalIn = movements.filter { it.isInflow }.sumOf { it.amount }
        val totalOut = movements.filter { !it.isInflow }.sumOf { it.amount }
        return buildList {
            add("HISTORIAL CAJA CHICA DE PRÉSTAMOS RRHH")
            add("RANGO: $startDateKey al $endDateKey")
            add("SALDO ACTUAL CAJA CHICA: ${formatNetCurrency("C$", currentBalance)}")
            add("ENTRADAS EN RANGO: +${formatNetCurrency("C$", totalIn)}")
            add("SALIDAS EN RANGO:  -${formatNetCurrency("C$", totalOut)}")
            add("TOTAL MOVIMIENTOS: ${movements.size}")
            add("--------------------------------")
            add("FECHA | USUARIO | TIPO | MONTO | SALDO")
            add("--------------------------------")
            if (movements.isEmpty()) {
                add("Sin movimientos en el rango seleccionado.")
            } else {
                movements.forEach { m ->
                    val sign = if (m.isInflow) "+" else "-"
                    val userLbl = m.userFullName.ifBlank { m.actorName.ifBlank { "Caja General" } }
                    add("${dateFmt.format(Date(m.createdAt))} | $userLbl | ${m.movementTypeEnum.shortLabelEs}")
                    add("  Monto: $sign${formatNetCurrency("C$", m.amount)} | Saldo: ${formatNetCurrency("C$", m.balanceAfter)} | ${m.folioNumber}")
                }
            }
        }
    }

    fun buildCajaToLoanTransfersAuditReportLines(
        transfers: List<HrLoanFundMovementEntity>,
        currentCajaBalance: Double,
        currentLoanFundBalance: Double,
        startDateKey: String,
        endDateKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val totalTransferred = HrManagementEngine.roundMoney(transfers.sumOf { it.amount })
        return buildList {
            add("AUDITORÍA DE GIROS: CAJA -> PRÉSTAMOS RRHH")
            add("INTERVALO: ${startDateKey.ifBlank { "Inicio" }} al ${endDateKey.ifBlank { "Hoy" }}")
            add("SALDO ACTUAL CAJA (BANCA): ${formatNetCurrency("C$", currentCajaBalance)}")
            add("SALDO FONDO PRÉSTAMOS:     ${formatNetCurrency("C$", currentLoanFundBalance)}")
            add("CANTIDAD DE GIROS:         ${transfers.size}")
            add("TOTAL GIRADO EN RANGO:     ${formatNetCurrency("C$", totalTransferred)}")
            add("--------------------------------")
            if (transfers.isEmpty()) {
                add("Sin giros registrados en el intervalo de fechas.")
            } else {
                transfers.forEach { m ->
                    add("${dateFmt.format(Date(m.createdAt))} | Folio: ${m.folioNumber}")
                    add("  Ejecutado por: ${m.actorName.ifBlank { "Sistema" }} (${m.userRole})")
                    if (m.userFullName.isNotBlank()) {
                        add("  Destino/Ref.: ${m.userFullName}")
                    }
                    if (m.notes.isNotBlank()) {
                        add("  Motivo: ${m.notes}")
                    }
                    add("  Monto Girado: ${formatNetCurrency("C$", m.amount)} | Saldo Fondo: ${formatNetCurrency("C$", m.balanceAfter)}")
                }
            }
            add("--------------------------------")
            add("Auditoría Caja / RRHH: __________________")
        }
    }

    /**
     * Computes all loan installments scheduled for the current calendar day (Cobranza del Día),
     * including paid/pending counts, monetary totals, and assigned Administrator resolution for
     * Sellers and Rotators (while displaying only user type for other roles).
     */
    fun computeDailyCollectionSummary(
        loans: List<InternalLoanEntity>,
        movements: List<HrLoanFundMovementEntity>,
        receipts: List<PayrollReceiptEntity>,
        users: List<UserEntity>,
        booths: List<BoothEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity>,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DailyLoanCollectionSummary {
        val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
        val displayFmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "NI")).apply { this.timeZone = timeZone }
        val todayDisplay = displayFmt.format(Date(serverNowMillis))

        val usersById = users.associateBy { it.id }
        val boothsById = booths.associateBy { it.id }
        val approvedLoans = loans.filter { it.statusEnum == ApprovalStatus.APPROVED }

        val dailyRows = mutableListOf<DailyLoanCollectionRow>()

        approvedLoans.forEach { loan ->
            val installmentStatuses = buildLoanInstallmentStatusRows(
                loan = loan,
                movements = movements,
                receipts = receipts,
                timeZone = timeZone
            )
            val totalInst = installmentStatuses.size.coerceAtLeast(loan.effectiveDurationPeriods)
            val todayInstallments = installmentStatuses.filter { inst ->
                HrManagementEngine.dateKeyOf(inst.dueDateMillis, timeZone) == todayKey
            }
            if (todayInstallments.isEmpty()) return@forEach

            val employee = usersById[loan.employeeId]
            val role = employee?.roleEnum ?: UserRole.SELLER
            val isSellerOrRotator = role == UserRole.SELLER || role == UserRole.ROTATOR

            val assignedAdminName: String? = if (isSellerOrRotator) {
                val directAdmin = employee?.administratorId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { usersById[it]?.fullName?.takeIf { name -> name.isNotBlank() } }

                val boothAdmin = directAdmin ?: run {
                    val matchedBooth = booths.firstOrNull { b ->
                        b.assignedSellerId == loan.employeeId ||
                            (employee != null && employee.assignedBoothId.isNotBlank() && b.id == employee.assignedBoothId)
                    }
                    matchedBooth?.adminId
                        ?.takeIf { it.isNotBlank() }
                        ?.let { usersById[it]?.fullName?.takeIf { name -> name.isNotBlank() } }
                }

                val rotatorAdmin = boothAdmin ?: if (role == UserRole.ROTATOR) {
                    val activeAssign = rotatorAssignments
                        .filter { it.rotatorId == loan.employeeId && it.status != RotatorBoothAssignmentEntity.STATUS_CANCELLED }
                        .sortedByDescending { it.createdAt }
                        .firstOrNull()
                    val fromAssignAdmin = activeAssign?.adminId
                        ?.takeIf { it.isNotBlank() }
                        ?.let { usersById[it]?.fullName?.takeIf { name -> name.isNotBlank() } }
                    fromAssignAdmin ?: activeAssign?.boothId
                        ?.let { boothsById[it]?.adminId }
                        ?.let { usersById[it]?.fullName?.takeIf { name -> name.isNotBlank() } }
                } else null

                rotatorAdmin ?: employee?.createdByUserId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { id -> usersById[id]?.takeIf { it.roleEnum == UserRole.ADMINISTRATOR }?.fullName?.takeIf { it.isNotBlank() } }
            } else {
                null
            }

            val assignmentLabel = if (isSellerOrRotator) {
                "Admin asignado: ${assignedAdminName ?: "Sin administrador asignado"}"
            } else {
                role.labelEs
            }

            todayInstallments.forEach { inst ->
                dailyRows.add(
                    DailyLoanCollectionRow(
                        loan = loan,
                        employee = employee,
                        employeeName = employee?.fullName?.ifBlank { loan.employeeName } ?: loan.employeeName,
                        employeeRole = role,
                        roleLabel = role.labelEs,
                        isSellerOrRotator = isSellerOrRotator,
                        assignedAdminName = assignedAdminName,
                        assignmentDisplayLabel = assignmentLabel,
                        installmentNumber = inst.installmentNumber,
                        totalInstallments = totalInst,
                        dueDateMillis = inst.dueDateMillis,
                        dueDateLabel = inst.dueDateLabel,
                        paidDateLabel = inst.paidDateLabel,
                        amount = inst.amount,
                        capitalAmount = inst.capitalAmount,
                        interestAmount = inst.interestAmount,
                        isPaid = inst.isCancelledPaid,
                        statusLabel = if (inst.isCancelledPaid) "Cancelada" else "Pendiente por pagar"
                    )
                )
            }
        }

        val sortedRows = dailyRows.sortedWith(
            compareBy<DailyLoanCollectionRow> { it.isPaid }
                .thenBy { it.employeeName.lowercase(Locale.ROOT) }
                .thenBy { it.installmentNumber }
        )

        val paidRows = sortedRows.filter { it.isPaid }
        val pendingRows = sortedRows.filter { !it.isPaid }

        return DailyLoanCollectionSummary(
            dateKey = todayKey,
            dateDisplayLabel = todayDisplay,
            rows = sortedRows,
            totalInstallmentsCount = sortedRows.size,
            paidInstallmentsCount = paidRows.size,
            pendingInstallmentsCount = pendingRows.size,
            totalAmountDue = HrManagementEngine.roundMoney(sortedRows.sumOf { it.amount }),
            paidAmount = HrManagementEngine.roundMoney(paidRows.sumOf { it.amount }),
            pendingAmount = HrManagementEngine.roundMoney(pendingRows.sumOf { it.amount })
        )
    }

    /**
     * Evaluates automatic loan installment deduction when generating a collection invoice
     * for a commission-based seller (`CompensationType.PERCENTAGE`).
     *
     * Rules:
     * - Only active, approved internal loans belonging to [sellerId] are checked.
     * - Only unpaid installments whose due date is TODAY or PAST DUE (`dueDateKey <= todayKey`) qualify.
     * - An installment is deducted from [grossCommissionAmount] ONLY when the remaining available
     *   commission is greater than or equal to the full installment amount (`remaining >= inst.amount`).
     * - If the commission generated is less than the installment amount, NO partial deduction is made;
     *   the installment remains pending until a future invoice's commission covers it in full.
     */
    fun evaluateCommissionLoanInstallmentDeduction(
        sellerId: String,
        compensationType: CompensationType,
        grossCommissionAmount: Double,
        loans: List<InternalLoanEntity>,
        movements: List<HrLoanFundMovementEntity>,
        receipts: List<PayrollReceiptEntity>,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): CommissionLoanDeductionPlan {
        val safeGross = HrManagementEngine.roundMoney(grossCommissionAmount.coerceAtLeast(0.0))
        if (compensationType != CompensationType.PERCENTAGE || sellerId.isBlank()) {
            return CommissionLoanDeductionPlan(
                grossCommissionAmount = safeGross,
                netSellerCommissionAfterLoan = safeGross
            )
        }

        val activeSellerLoans = loans.filter { loan ->
            loan.employeeId == sellerId &&
                loan.statusEnum == ApprovalStatus.APPROVED &&
                loan.isActiveOutstanding
        }
        if (activeSellerLoans.isEmpty()) {
            return CommissionLoanDeductionPlan(
                hasActiveLoans = false,
                grossCommissionAmount = safeGross,
                netSellerCommissionAfterLoan = safeGross
            )
        }

        val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
        val dueOrOverdueItems = mutableListOf<CommissionLoanDueInstallmentItem>()

        activeSellerLoans.forEach { loan ->
            val scheduleRows = buildLoanInstallmentStatusRows(
                loan = loan,
                movements = movements,
                receipts = receipts,
                timeZone = timeZone
            )
            val totalInstallments = scheduleRows.size.coerceAtLeast(loan.effectiveDurationPeriods)
            scheduleRows
                .filter { !it.isCancelledPaid && it.amount > 0.005 }
                .forEach { inst ->
                    val instDateKey = HrManagementEngine.dateKeyOf(inst.dueDateMillis, timeZone)
                    if (instDateKey <= todayKey) {
                        dueOrOverdueItems.add(
                            CommissionLoanDueInstallmentItem(
                                loan = loan,
                                installmentNumber = inst.installmentNumber,
                                totalInstallments = totalInstallments,
                                dueDateMillis = inst.dueDateMillis,
                                dueDateLabel = inst.dueDateLabel,
                                isOverdue = instDateKey < todayKey,
                                amount = HrManagementEngine.roundMoney(inst.amount),
                                capitalAmount = HrManagementEngine.roundMoney(inst.capitalAmount),
                                interestAmount = HrManagementEngine.roundMoney(inst.interestAmount)
                            )
                        )
                    }
                }
        }

        val orderedItems = dueOrOverdueItems.sortedWith(
            compareBy<CommissionLoanDueInstallmentItem> { it.dueDateMillis }
                .thenBy { it.loan.createdAt }
                .thenBy { it.installmentNumber }
        )

        if (orderedItems.isEmpty()) {
            return CommissionLoanDeductionPlan(
                hasActiveLoans = true,
                grossCommissionAmount = safeGross,
                netSellerCommissionAfterLoan = safeGross
            )
        }

        var remainingCommission = safeGross
        val deducted = mutableListOf<CommissionLoanDueInstallmentItem>()
        val skipped = mutableListOf<CommissionLoanDueInstallmentItem>()
        val blockedLoanIds = mutableSetOf<String>()

        orderedItems.forEach { item ->
            if (item.loan.id in blockedLoanIds) {
                skipped.add(item)
            } else if (remainingCommission + 0.005 >= item.amount) {
                deducted.add(item)
                remainingCommission = HrManagementEngine.roundMoney((remainingCommission - item.amount).coerceAtLeast(0.0))
            } else {
                // Never partially deduct; block subsequent installments of this same loan until this one is covered
                blockedLoanIds.add(item.loan.id)
                skipped.add(item)
            }
        }

        val totalDueAmount = HrManagementEngine.roundMoney(orderedItems.sumOf { it.amount })
        val totalDeductedAmount = HrManagementEngine.roundMoney(deducted.sumOf { it.amount })
        val netCommission = HrManagementEngine.roundMoney((safeGross - totalDeductedAmount).coerceAtLeast(0.0))

        val summaryDetail = deducted.joinToString(" | ") { item ->
            val statusTag = if (item.isOverdue) "Vencida ${item.dueDateLabel}" else "Hoy ${item.dueDateLabel}"
            "${item.loan.displayFolio} Cuota #${item.installmentNumber}/${item.totalInstallments} ($statusTag): ${formatNetCurrency("C$", item.amount)}"
        }

        val skippedNotice = if (skipped.isNotEmpty()) {
            val firstSkipped = skipped.first()
            val statusTag = if (firstSkipped.isOverdue) "vencida (${firstSkipped.dueDateLabel})" else "del día (${firstSkipped.dueDateLabel})"
            if (deducted.isEmpty()) {
                "Cuota #${firstSkipped.installmentNumber} $statusTag por ${formatNetCurrency("C$", firstSkipped.amount)} NO deducida: la comisión generada (${formatNetCurrency("C$", safeGross)}) es menor al monto de la cuota. Se deducirá cuando la comisión cubra la cuota."
            } else {
                "Queda cuota #${firstSkipped.installmentNumber} $statusTag por ${formatNetCurrency("C$", firstSkipped.amount)} pendiente (saldo de comisión ${formatNetCurrency("C$", netCommission)} insuficiente para cubrirla)."
            }
        } else {
            ""
        }

        return CommissionLoanDeductionPlan(
            hasActiveLoans = true,
            allDueOrOverdueInstallments = orderedItems,
            deductedInstallments = deducted,
            skippedInstallments = skipped,
            totalDueOrOverdueAmount = totalDueAmount,
            totalDeductedAmount = totalDeductedAmount,
            grossCommissionAmount = safeGross,
            netSellerCommissionAfterLoan = netCommission,
            summaryDetail = summaryDetail,
            skippedNotice = skippedNotice
        )
    }
}

