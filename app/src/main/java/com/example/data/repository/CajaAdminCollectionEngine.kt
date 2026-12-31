package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

data class CajaAdminOperationalDiscountRow(
    val id: String,
    val sourceLabel: String, // "Descuento Factura" o "Descuento Admin Caja" o "Gasto Utilería"
    val categoryLabel: String,
    val reason: String,
    val dateKey: String,
    val dateMillis: Long,
    val amount: Double,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val invoiceFolio: String,
    val detailedByName: String,
    val evaluationStatus: InvoiceDiscountEvaluationStatus?,
    val evaluationNote: String,
    val discountEntityId: String?,
    val isLinkedToPendingInvoice: Boolean,
    val sellerName: String = "",
    val invoiceId: String = "",
    val isBillingDiscount: Boolean = true,
    val isSettledInPaidCajaInvoice: Boolean = false,
    val detailedByRoleLabel: String = ""
)

data class CajaAdminDeletedDiscountRow(
    val id: String,
    val reportFolio: String,
    val invoiceFolio: String,
    val boothLabel: String,
    val discountTypeLabel: String,
    val amount: Double,
    val detailedByName: String,
    val deletedByName: String,
    val reason: String,
    val deletedAtMillis: Long,
    val dateLabel: String,
    val alertId: String = "",
    val discountEntityId: String? = null,
    val detailedByRoleLabel: String = ""
)

data class DeletedBillingDiscountReport(
    val reportFolio: String,
    val discountId: String,
    val invoiceId: String,
    val invoiceFolio: String,
    val adminId: String,
    val adminName: String,
    val sellerName: String,
    val boothCode: String,
    val boothName: String,
    val discountTypeLabel: String,
    val originalDetail: String,
    val amount: Double,
    val originalDateMillis: Long,
    val detailedByName: String,
    val detailedByRoleLabel: String,
    val deletedByName: String,
    val deletedByRoleLabel: String,
    val deletedAtMillis: Long,
    val deletionReason: String,
    val invoiceRecalculated: Boolean,
    val updatedInvoiceTotal: Double? = null
)

data class CajaAdminDueLoanSummary(
    val loan: InternalLoanEntity,
    val installmentNumber: Int,
    val totalInstallments: Int,
    val dueDateKey: String,
    val dueDateLabel: String,
    val amount: Double,
    val capitalAmount: Double,
    val interestAmount: Double,
    val isOverdue: Boolean,
    val detailSummary: String
)

data class CajaAdminOverview(
    val admin: UserEntity,
    val isCommissionAdmin: Boolean,
    val compensationLabel: String,
    val boothsCount: Int,
    val assignedBooths: List<BoothEntity>,
    val commissionSellersCount: Int,
    val fixedSellersCount: Int,
    val rotatorsCount: Int,
    val pendingCollectionInvoices: List<CollectionInvoiceEntity>,
    val collectedDrawsCount: Int,
    val collectedSalesTotal: Double,
    val collectedPrizesTotal: Double,
    val adminCommissionPct: Double,
    val adminCommissionAmount: Double,
    val commissionSellersTotalAmount: Double,
    val operationalExpensePct: Double,
    val operationalExpenseCommissionAmount: Double,
    val operationalDiscountsHistory: List<CajaAdminOperationalDiscountRow>,
    val operationalDiscountsTotalAll: Double,
    val pendingInvoicesOperationalDiscountsTotal: Double,
    val pendingInvoicesDiscountsPendingReviewCount: Int,
    val fixedSalarySellerDiscountsTotal: Double,
    val reclaimedPrizesHeldByAdmin: List<ReclaimedPendingPrizeEntity>,
    val reclaimedPrizesTotalAmount: Double,
    val dueAdminLoanSummary: CajaAdminDueLoanSummary?,
    val allDueAdminLoanItems: List<CajaAdminDueLoanSummary>,
    val allDueAdminLoansTotal: Double,
    val uncollectedFinishedDrawsCount: Int,
    val uncollectedFinishedSalesTotal: Double,
    val uncollectedFinishedPrizesTotal: Double,
    val uncollectedFinishedBalance: Double,
    val activeDrawsCount: Int,
    val activeDrawsSalesTotal: Double,
    /** Net cash required by Caja from collected draws BEFORE optional reclaimed prizes & admin loan installment. */
    val baseNetToCajaWithoutReclaimedOrLoan: Double,
    val activeOpenCajaInvoice: CajaAdminInvoiceEntity?,
    val pastCajaInvoices: List<CajaAdminInvoiceEntity>,
    val boothOverviews: List<BoothCollectionOverview>,
    val deletedDiscountsHistory: List<CajaAdminDeletedDiscountRow> = emptyList(),
    val verifiedUnsettledDiscountsTotal: Double = 0.0,
    val uncollectedFinishedSellerCommissionTotal: Double = 0.0,
    val uncollectedFinishedAdminCommissionAmount: Double = 0.0,
    val uncollectedFinishedAdminOpExpenseAmount: Double = 0.0,
    val uncollectedFinishedAdminCommissionTotal: Double = 0.0
) {
    fun computeFinalTotalRequired(
        includeReclaimedPrizes: Boolean,
        includeAdminLoan: Boolean,
        cajaAdjustment: Double = 0.0
    ): Double {
        val reclaimedPart = if (includeReclaimedPrizes) reclaimedPrizesTotalAmount else 0.0
        val loanPart = if (includeAdminLoan) (dueAdminLoanSummary?.amount ?: 0.0) else 0.0
        return CajaAdminCollectionEngine.roundMoney(
            (baseNetToCajaWithoutReclaimedOrLoan + reclaimedPart + loanPart + cajaAdjustment).coerceAtLeast(0.0)
        )
    }

    val hasBillablePendingCash: Boolean
        get() = pendingCollectionInvoices.isNotEmpty() ||
            reclaimedPrizesHeldByAdmin.isNotEmpty() ||
            dueAdminLoanSummary != null

    /**
     * All billing discounts for this administrator that have NOT yet been settled/deducted
     * in a previous confirmed-paid Caja invoice.
     */
    val unsettledBillingDiscounts: List<CajaAdminOperationalDiscountRow>
        get() = operationalDiscountsHistory.filter { row ->
            row.isBillingDiscount &&
                row.discountEntityId != null &&
                !row.isSettledInPaidCajaInvoice &&
                row.evaluationStatus != InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA
        }

    /**
     * Billing discounts that have been APPROVED/validated by Caja and not yet settled in a paid invoice.
     * Only these discounts are deducted from the invoice.
     */
    val approvedUnsettledDiscounts: List<CajaAdminOperationalDiscountRow>
        get() = unsettledBillingDiscounts.filter {
            it.evaluationStatus == InvoiceDiscountEvaluationStatus.APPROVED
        }

    /**
     * Billing discounts that have NOT yet been approved by Caja and are NOT settled in a paid invoice.
     */
    val unapprovedPendingDiscounts: List<CajaAdminOperationalDiscountRow>
        get() = unsettledBillingDiscounts.filter {
            it.evaluationStatus != InvoiceDiscountEvaluationStatus.APPROVED &&
                it.evaluationStatus != InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA
        }

    val approvedUnsettledTotal: Double
        get() = CajaAdminCollectionEngine.roundMoney(approvedUnsettledDiscounts.sumOf { it.amount })

    val unapprovedPendingTotal: Double
        get() = CajaAdminCollectionEngine.roundMoney(unapprovedPendingDiscounts.sumOf { it.amount })

    val deletedDiscountsTotal: Double
        get() = CajaAdminCollectionEngine.roundMoney(deletedDiscountsHistory.sumOf { it.amount })

    val totalManagedDiscountsCount: Int
        get() = approvedUnsettledDiscounts.size + unapprovedPendingDiscounts.size + deletedDiscountsHistory.size

    val totalManagedDiscountsAmount: Double
        get() = CajaAdminCollectionEngine.roundMoney(
            approvedUnsettledTotal + unapprovedPendingTotal + deletedDiscountsTotal
        )
}

object CajaAdminCollectionEngine {

    fun roundMoney(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun buildAllAdminOverviews(
        tenantId: String,
        users: List<UserEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        collectionInvoices: List<CollectionInvoiceEntity>,
        collectionDiscounts: List<CollectionInvoiceDiscountEntity>,
        adminUtileriaExpenses: List<AdminUtileriaExpenseEntity>,
        reclaimedPendingPrizes: List<ReclaimedPendingPrizeEntity>,
        rotatorCashCollections: List<RotatorCashCollectionEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        loans: List<InternalLoanEntity>,
        loanFundMovements: List<HrLoanFundMovementEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        cajaAdminInvoices: List<CajaAdminInvoiceEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        fraudAlerts: List<FraudAnomalyAlertEntity> = emptyList()
    ): List<CajaAdminOverview> {
        val admins = users
            .filter { it.tenantId == tenantId && it.roleEnum == UserRole.ADMINISTRATOR && !it.isLiquidated }
            .sortedWith(compareByDescending<UserEntity> { it.isActive }.thenBy { it.fullName.lowercase(Locale.ROOT) })

        return admins.map { admin ->
            buildAdminOverview(
                admin = admin,
                tenantId = tenantId,
                users = users,
                booths = booths,
                draws = draws,
                tickets = tickets,
                dailyRegistry = dailyRegistry,
                persistedFinishedRecords = persistedFinishedRecords,
                collectionInvoices = collectionInvoices,
                collectionDiscounts = collectionDiscounts,
                adminUtileriaExpenses = adminUtileriaExpenses,
                reclaimedPendingPrizes = reclaimedPendingPrizes,
                rotatorCashCollections = rotatorCashCollections,
                winningNumberSales = winningNumberSales,
                loans = loans,
                loanFundMovements = loanFundMovements,
                payrollReceipts = payrollReceipts,
                cajaAdminInvoices = cajaAdminInvoices,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                fraudAlerts = fraudAlerts
            )
        }
    }

    fun buildAdminOverview(
        admin: UserEntity,
        tenantId: String,
        users: List<UserEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        collectionInvoices: List<CollectionInvoiceEntity>,
        collectionDiscounts: List<CollectionInvoiceDiscountEntity>,
        adminUtileriaExpenses: List<AdminUtileriaExpenseEntity>,
        reclaimedPendingPrizes: List<ReclaimedPendingPrizeEntity>,
        rotatorCashCollections: List<RotatorCashCollectionEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        loans: List<InternalLoanEntity>,
        loanFundMovements: List<HrLoanFundMovementEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        cajaAdminInvoices: List<CajaAdminInvoiceEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        fraudAlerts: List<FraudAnomalyAlertEntity> = emptyList()
    ): CajaAdminOverview {
        val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
        val isCommissionAdmin = admin.compEnum == CompensationType.PERCENTAGE
        val compLabel = if (isCommissionAdmin) {
            "Comisión (${"%.1f".format(Locale.US, admin.commissionPct)}% • G.Op ${"%.1f".format(Locale.US, admin.operationalExpensePct)}%)"
        } else {
            val periodLbl = if (admin.isBiweeklyFixedSalary) "Quincenal" else "Mensual"
            "Pago Fijo ($periodLbl)"
        }

        // 1. Assigned booths & sellers/rotators
        val assignedBooths = booths
            .filter { it.tenantId == tenantId && it.adminId == admin.id }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
        val assignedBoothIds = assignedBooths.map { it.id }.toSet()
        val assignedSellerIdsFromBooths = assignedBooths.mapNotNull { it.assignedSellerId }.toSet()

        val adminSellers = users.filter { u ->
            u.tenantId == tenantId &&
                u.roleEnum == UserRole.SELLER &&
                !u.isLiquidated &&
                (u.administratorId == admin.id || u.id in assignedSellerIdsFromBooths)
        }.distinctBy { it.id }

        val commissionSellersCount = adminSellers.count { it.compEnum == CompensationType.PERCENTAGE }
        val fixedSellersCount = adminSellers.count { it.compEnum == CompensationType.FIXED }
        val rotatorsCount = users.count { u ->
            u.tenantId == tenantId && u.roleEnum == UserRole.ROTATOR && !u.isLiquidated && u.administratorId == admin.id
        }

        // 2. Collected seller invoices pending delivery to Caja (PAYMENT_RECEIVED)
        val pendingDeliveryInvoices = collectionInvoices
            .filter { it.adminId == admin.id && it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED }
            .sortedByDescending { it.createdAt }
        val pendingDeliveryInvoiceIds = pendingDeliveryInvoices.map { it.id }.toSet()

        val treasuryReq = CollectionInvoiceEngine.computeAdminTreasuryRequirement(
            admin = admin,
            invoices = pendingDeliveryInvoices
        )

        // 3. Reclaimed unpaid winning tickets currently held by Admin (HELD_BY_ADMIN)
        val reclaimedHeldByAdmin = reclaimedPendingPrizes
            .filter { it.adminId == admin.id && it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN }
            .sortedByDescending { it.createdAt }
        val reclaimedTotalAmt = roundMoney(reclaimedHeldByAdmin.sumOf { it.prizeAmount })

        // 4. Caja-Admin Invoices lookup (computed early to identify discounts already validated/settled in paid invoices)
        val adminCajaInvoices = cajaAdminInvoices
            .filter { it.adminId == admin.id && it.tenantId == tenantId }
            .sortedByDescending { it.createdAt }
        val activeOpenCajaInvoice = adminCajaInvoices.firstOrNull { it.isOpen }
        val pastCajaInvoices = adminCajaInvoices.filter { it.isConfirmedPaid }
        val paidCajaInvoiceIds = pastCajaInvoices.map { it.id }.toSet()
        val paidCajaInvoiceFolios = pastCajaInvoices.map { it.invoiceFolio }.filter { it.isNotBlank() }.toSet()
        val paidCollectionInvoiceIds = pastCajaInvoices.flatMap { it.includedCollectionInvoiceIds }.toSet()

        // 5. Operational Expense Discounts History (CollectionInvoiceDiscountEntity + AdminUtileriaExpenseEntity)
        // Show discounts declared by: Administrador, Rotador, and Vendedor de tipo Pago Fijo.
        val usersById = users.associateBy { it.id }
        val adminDiscountsRaw = collectionDiscounts
            .filter { it.adminId == admin.id && !isCajaFixedCatalogOrPayment(it.invoiceId) }

        val eligibleAdminDiscounts = adminDiscountsRaw.filter { d ->
            when (d.detailedByRoleEnum) {
                UserRole.ADMINISTRATOR, UserRole.OWNER, UserRole.MANAGEMENT, UserRole.ROTATOR -> true
                UserRole.SELLER -> {
                    val declarer = usersById[d.detailedByUserId] ?: usersById[d.sellerId]
                    declarer == null || declarer.compEnum == CompensationType.FIXED
                }
                else -> true
            }
        }

        val discountRows = eligibleAdminDiscounts
            .filter { it.evaluationStatusEnum != InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA }
            .map { d ->
                val srcLabel = when {
                    d.invoiceId == ADMIN_DIRECT_DISCOUNT_INVOICE_ID -> "Descuento Admin Caja"
                    d.invoiceFolio.startsWith("FCA-") -> "Descuento Factura Caja"
                    else -> "Descuento Factura"
                }
                val roleLabel = when (d.detailedByRoleEnum) {
                    UserRole.ROTATOR -> "Rotador"
                    UserRole.SELLER -> "Vendedor (Pago Fijo)"
                    UserRole.ADMINISTRATOR -> "Administrador"
                    else -> d.detailedByRoleLabelEs
                }
                val isSettledInPaid = d.invoiceId in paidCajaInvoiceIds ||
                    d.invoiceId in paidCollectionInvoiceIds ||
                    (d.invoiceFolio.isNotBlank() && d.invoiceFolio in paidCajaInvoiceFolios)
                CajaAdminOperationalDiscountRow(
                    id = "disc_${d.id}",
                    sourceLabel = srcLabel,
                    categoryLabel = d.discountTypeLabel.ifBlank { d.discountTypeEnum.labelEs },
                    reason = d.detail.ifBlank { d.discountTypeLabel.ifBlank { d.discountTypeEnum.labelEs } },
                    dateKey = d.discountDateKey,
                    dateMillis = d.discountDateMillis,
                    amount = roundMoney(d.amount),
                    boothId = d.boothId,
                    boothCode = d.boothCode,
                    boothName = d.boothName.ifBlank { "General Facturación" },
                    invoiceFolio = d.invoiceFolio,
                    detailedByName = d.detailedByName.ifBlank { d.adminName },
                    evaluationStatus = d.evaluationStatusEnum,
                    evaluationNote = d.evaluationNote,
                    discountEntityId = d.id,
                    isLinkedToPendingInvoice = d.invoiceId in pendingDeliveryInvoiceIds,
                    sellerName = d.sellerName,
                    invoiceId = d.invoiceId,
                    isBillingDiscount = true,
                    isSettledInPaidCajaInvoice = isSettledInPaid,
                    detailedByRoleLabel = roleLabel
                )
            }

        val unsettledBillingRows = discountRows.filter { !it.isSettledInPaidCajaInvoice }
        val approvedUnsettledTotal = roundMoney(
            unsettledBillingRows
                .filter { it.evaluationStatus == InvoiceDiscountEvaluationStatus.APPROVED }
                .sumOf { it.amount }
        )
        val unapprovedOnPendingInvAmount = roundMoney(
            unsettledBillingRows
                .filter {
                    it.invoiceId in pendingDeliveryInvoiceIds &&
                        it.evaluationStatus != InvoiceDiscountEvaluationStatus.APPROVED
                }
                .sumOf { it.amount }
        )
        val approvedOutsidePendingInvAmount = roundMoney(
            unsettledBillingRows
                .filter {
                    it.invoiceId !in pendingDeliveryInvoiceIds &&
                        it.evaluationStatus == InvoiceDiscountEvaluationStatus.APPROVED
                }
                .sumOf { it.amount }
        )

        // Base net cash required BEFORE adding optional reclaimed prizes or admin loan installment.
        // For Fixed-Pay Admins, ONLY validated (APPROVED) unsettled discounts are deducted from the invoice.
        val baseNetWithoutReclaimedOrLoan = if (isCommissionAdmin) {
            roundMoney(
                treasuryReq.totalSales -
                    treasuryReq.totalPrizes -
                    treasuryReq.adminCommissionAmount -
                    treasuryReq.adminOperationalExpenseCommission -
                    treasuryReq.commissionSellersTotal -
                    treasuryReq.fixedSalarySellerDiscountsTotal
            )
        } else {
            val rawSellerInvoicesNet = pendingDeliveryInvoices.sumOf { inv ->
                (inv.adminCashInflowAmount - inv.adminCashOutflowAmount) - inv.reclaimedPendingPrizesAmount
            }
            roundMoney(
                (rawSellerInvoicesNet + unapprovedOnPendingInvAmount - approvedOutsidePendingInvAmount)
                    .coerceAtLeast(0.0)
            )
        }

        val softDeletedEntities = eligibleAdminDiscounts.filter {
            it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA
        }
        val deletedDiscountRows = parseDeletedDiscountsForAdmin(
            adminId = admin.id,
            tenantId = tenantId,
            fraudAlerts = fraudAlerts,
            softDeletedDiscounts = softDeletedEntities,
            timeZone = timeZone
        )

        val utileriaRows = adminUtileriaExpenses
            .filter { it.adminId == admin.id }
            .map { u ->
                CajaAdminOperationalDiscountRow(
                    id = "util_${u.id}",
                    sourceLabel = "Gasto Utilería",
                    categoryLabel = u.itemTypeEnum.labelEs,
                    reason = u.description.ifBlank { u.itemTypeEnum.labelEs },
                    dateKey = u.expenseDateKey,
                    dateMillis = u.expenseDateMillis,
                    amount = roundMoney(u.amount),
                    boothId = u.boothId,
                    boothCode = u.boothCode,
                    boothName = u.boothName,
                    invoiceFolio = "UTILERÍA",
                    detailedByName = u.adminName,
                    evaluationStatus = null,
                    evaluationNote = "",
                    discountEntityId = null,
                    isLinkedToPendingInvoice = false,
                    sellerName = "",
                    invoiceId = "",
                    isBillingDiscount = false
                )
            }

        val allOperationalDiscounts = (discountRows + utileriaRows).sortedByDescending { it.dateMillis }
        val operationalDiscountsAllTotal = roundMoney(allOperationalDiscounts.sumOf { it.amount })
        val pendingInvoicesDiscountsTotal = if (isCommissionAdmin) {
            roundMoney(pendingDeliveryInvoices.sumOf { it.totalDiscountsAmount })
        } else {
            approvedUnsettledTotal
        }
        val pendingReviewDiscountsCount = unsettledBillingRows.count {
            it.evaluationStatus != InvoiceDiscountEvaluationStatus.APPROVED
        }

        // 5. Active Administrator Loan Installments due today or overdue (<= todayKey)
        val activeAdminLoans = loans.filter {
            it.employeeId == admin.id &&
                it.statusEnum == ApprovalStatus.APPROVED &&
                it.isActiveOutstanding
        }.sortedBy { it.createdAt }

        val dueLoanItems = mutableListOf<CajaAdminDueLoanSummary>()
        activeAdminLoans.forEach { loan ->
            val rows = HrLoanEngine.buildLoanInstallmentStatusRows(
                loan = loan,
                movements = loanFundMovements,
                receipts = payrollReceipts,
                timeZone = timeZone
            )
            val totalInst = rows.size.coerceAtLeast(loan.effectiveDurationPeriods)
            rows.filter { !it.isCancelledPaid }.forEach { inst ->
                val instDateKey = HrManagementEngine.dateKeyOf(inst.dueDateMillis, timeZone)
                if (instDateKey <= todayKey) {
                    val isOverdue = instDateKey < todayKey
                    val statusTxt = if (isOverdue) "Vencida" else "Vence Hoy"
                    dueLoanItems.add(
                        CajaAdminDueLoanSummary(
                            loan = loan,
                            installmentNumber = inst.installmentNumber,
                            totalInstallments = totalInst,
                            dueDateKey = instDateKey,
                            dueDateLabel = inst.dueDateLabel,
                            amount = roundMoney(inst.amount),
                            capitalAmount = roundMoney(inst.capitalAmount),
                            interestAmount = roundMoney(inst.interestAmount),
                            isOverdue = isOverdue,
                            detailSummary = "${loan.displayFolio} • Cuota #${inst.installmentNumber}/$totalInst ($statusTxt: ${inst.dueDateLabel})"
                        )
                    )
                }
            }
        }
        val orderedDueLoans = dueLoanItems.sortedWith(
            compareBy<CajaAdminDueLoanSummary> { it.dueDateKey }.thenBy { it.installmentNumber }
        )
        val primaryDueLoan = orderedDueLoans.firstOrNull()
        val totalDueLoansAmt = roundMoney(orderedDueLoans.sumOf { it.amount })

        // 6. Finalized draws NOT YET collected by Admin (Total Venta - Total Premios)
        val tenantRegistry = dailyRegistry.filter { it.tenantId == tenantId }
        val tenantFinished = persistedFinishedRecords.filter { it.tenantId == tenantId }
        val boothOverviews = assignedBooths.map { booth ->
            CollectionInvoiceEngine.buildBoothOverview(
                booth = booth,
                tenantId = tenantId,
                users = users,
                draws = draws,
                booths = booths,
                tickets = tickets,
                dailyRegistry = tenantRegistry,
                persistedFinishedRecords = tenantFinished,
                invoices = collectionInvoices,
                rotatorCashCollections = rotatorCashCollections,
                winningNumberSales = winningNumberSales,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }
        val uncollectedDrawsCount = boothOverviews.sumOf { it.pendingDrawsCount }
        val uncollectedSales = roundMoney(boothOverviews.sumOf { it.totalPendingSales })
        val uncollectedPrizes = roundMoney(boothOverviews.sumOf { it.totalPendingPrizes })
        val uncollectedSellerCommTotal = roundMoney(
            boothOverviews
                .filter { it.sellerCompensationType == CompensationType.PERCENTAGE }
                .sumOf { it.sellerCommissionAmount }
        )
        val uncollectedAdminCommAmt = if (isCommissionAdmin) {
            roundMoney(uncollectedSales * (admin.commissionPct.coerceIn(0.0, 100.0) / 100.0))
        } else {
            0.0
        }
        val uncollectedAdminOpCommAmt = if (isCommissionAdmin) {
            roundMoney(uncollectedSales * (admin.operationalExpensePct.coerceIn(0.0, 100.0) / 100.0))
        } else {
            0.0
        }
        val uncollectedAdminCommTotal = roundMoney(uncollectedAdminCommAmt + uncollectedAdminOpCommAmt)
        val uncollectedBalance = roundMoney(
            uncollectedSales -
                uncollectedPrizes -
                uncollectedSellerCommTotal -
                uncollectedAdminCommTotal
        )

        // 7. Total sales in ALL currently ACTIVE draws for this Administrator's booths
        val finalizedKeysToday = tenantFinished
            .filter { it.boothId in assignedBoothIds && it.shiftDayKey == todayKey }
            .map { "${it.boothId}|${it.drawId}" }
            .toSet()
        val drawsById = draws.associateBy { it.id }
        val activeTickets = tickets.filter { t ->
            t.tenantId == tenantId &&
                t.boothId in assignedBoothIds &&
                !t.isVoided &&
                !t.isPosDraft &&
                !t.isLoyaltyFreeTicket &&
                (
                    t.shiftStateEnum == ShiftAccountingState.ACTIVE_TRANSIT ||
                        (
                            HrManagementEngine.dateKeyOf(t.createdAt, timeZone) == todayKey &&
                                "${t.boothId}|${t.drawId}" !in finalizedKeysToday &&
                                (drawsById[t.drawId]?.isClosed == false)
                            )
                    )
        }
        val activeDrawsSales = roundMoney(activeTickets.sumOf { it.amount })
        val activeDrawsDistinctCount = activeTickets.map { "${it.boothId}|${it.drawId}" }.distinct().size

        // (adminCajaInvoices, activeOpenCajaInvoice, pastCajaInvoices resolved in step 4 above)

        return CajaAdminOverview(
            admin = admin,
            isCommissionAdmin = isCommissionAdmin,
            compensationLabel = compLabel,
            boothsCount = assignedBooths.size,
            assignedBooths = assignedBooths,
            commissionSellersCount = commissionSellersCount,
            fixedSellersCount = fixedSellersCount,
            rotatorsCount = rotatorsCount,
            pendingCollectionInvoices = pendingDeliveryInvoices,
            collectedDrawsCount = treasuryReq.collectedDrawsCount,
            collectedSalesTotal = treasuryReq.totalSales,
            collectedPrizesTotal = treasuryReq.totalPrizes,
            adminCommissionPct = treasuryReq.adminCommissionPct,
            adminCommissionAmount = treasuryReq.adminCommissionAmount,
            commissionSellersTotalAmount = treasuryReq.commissionSellersTotal,
            operationalExpensePct = treasuryReq.adminOperationalExpensePct,
            operationalExpenseCommissionAmount = treasuryReq.adminOperationalExpenseCommission,
            operationalDiscountsHistory = allOperationalDiscounts,
            operationalDiscountsTotalAll = operationalDiscountsAllTotal,
            pendingInvoicesOperationalDiscountsTotal = pendingInvoicesDiscountsTotal,
            pendingInvoicesDiscountsPendingReviewCount = pendingReviewDiscountsCount,
            fixedSalarySellerDiscountsTotal = treasuryReq.fixedSalarySellerDiscountsTotal,
            reclaimedPrizesHeldByAdmin = reclaimedHeldByAdmin,
            reclaimedPrizesTotalAmount = reclaimedTotalAmt,
            dueAdminLoanSummary = primaryDueLoan,
            allDueAdminLoanItems = orderedDueLoans,
            allDueAdminLoansTotal = totalDueLoansAmt,
            uncollectedFinishedDrawsCount = uncollectedDrawsCount,
            uncollectedFinishedSalesTotal = uncollectedSales,
            uncollectedFinishedPrizesTotal = uncollectedPrizes,
            uncollectedFinishedBalance = uncollectedBalance,
            activeDrawsCount = activeDrawsDistinctCount,
            activeDrawsSalesTotal = activeDrawsSales,
            baseNetToCajaWithoutReclaimedOrLoan = baseNetWithoutReclaimedOrLoan,
            activeOpenCajaInvoice = activeOpenCajaInvoice,
            pastCajaInvoices = pastCajaInvoices,
            boothOverviews = boothOverviews,
            deletedDiscountsHistory = deletedDiscountRows,
            verifiedUnsettledDiscountsTotal = approvedUnsettledTotal,
            uncollectedFinishedSellerCommissionTotal = uncollectedSellerCommTotal,
            uncollectedFinishedAdminCommissionAmount = uncollectedAdminCommAmt,
            uncollectedFinishedAdminOpExpenseAmount = uncollectedAdminOpCommAmt,
            uncollectedFinishedAdminCommissionTotal = uncollectedAdminCommTotal
        )
    }

    private fun parseDeletedDiscountsForAdmin(
        adminId: String,
        tenantId: String,
        fraudAlerts: List<FraudAnomalyAlertEntity>,
        softDeletedDiscounts: List<CollectionInvoiceDiscountEntity>,
        timeZone: TimeZone
    ): List<CajaAdminDeletedDiscountRow> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val folioRegex = Regex("""\[([^\]]+)]""")
        val amountRegex = Regex("""\(-C\$\s*([0-9][0-9,]*(?:\.[0-9]+)?)\)""")
        val softById = softDeletedDiscounts.associateBy { it.id }
        val matchedDiscountIds = mutableSetOf<String>()

        val alertRows = fraudAlerts
            .filter {
                it.tenantId == tenantId &&
                    it.category == ALERT_CATEGORY_DISCOUNT_DELETED &&
                    it.sellerId == adminId &&
                    !it.isResolved
            }
            .sortedByDescending { it.createdAt }
            .map { alert ->
                val parts = alert.message.split("|").map { it.trim() }
                fun field(prefix: String): String =
                    parts.firstOrNull { it.startsWith(prefix, ignoreCase = true) }
                        ?.substringAfter(":", "")
                        ?.trim()
                        .orEmpty()

                val reportFolio = folioRegex.find(alert.message)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val embeddedDiscountId = field("ID_DESC:").ifBlank { null }
                val linkedSoft = embeddedDiscountId?.let { softById[it] }
                if (linkedSoft != null) matchedDiscountIds.add(linkedSoft.id)

                val invoiceFolio = linkedSoft?.invoiceFolio ?: field("Factura:")
                val boothLabel = linkedSoft?.let {
                    if (it.boothCode.isNotBlank()) "${it.boothCode} • ${it.boothName}" else it.boothName.ifBlank { "General Facturación" }
                } ?: field("Puesto:").ifBlank { "General Facturación" }
                val rawTypeAndAmt = field("Motivo desc.:")
                val discountTypeLabel = linkedSoft?.discountTypeLabel?.ifBlank { linkedSoft.discountTypeEnum.labelEs }
                    ?: rawTypeAndAmt.substringBefore("(-").trim().ifBlank { "Descuento" }
                val amtStr = amountRegex.find(alert.message)?.groupValues?.getOrNull(1)?.replace(",", "").orEmpty()
                val amount = linkedSoft?.let { roundMoney(it.amount) } ?: roundMoney(amtStr.toDoubleOrNull() ?: 0.0)
                val rawDeclarer = field("Declaró:")
                val detailedBy = linkedSoft?.detailedByName?.ifBlank { linkedSoft.adminName }
                    ?: rawDeclarer.substringBefore("(").trim()
                val inferredRoleLabel = when {
                    linkedSoft != null -> when (linkedSoft.detailedByRoleEnum) {
                        UserRole.ROTATOR -> "Rotador"
                        UserRole.SELLER -> "Vendedor (Pago Fijo)"
                        UserRole.ADMINISTRATOR -> "Administrador"
                        else -> linkedSoft.detailedByRoleLabelEs
                    }
                    rawDeclarer.contains("Rotador", ignoreCase = true) -> "Rotador"
                    rawDeclarer.contains("Vendedor", ignoreCase = true) -> "Vendedor (Pago Fijo)"
                    rawDeclarer.contains("Administrador", ignoreCase = true) -> "Administrador"
                    else -> rawDeclarer.substringAfter("(", "").substringBefore(")").trim()
                }
                val deletedBy = linkedSoft?.evaluatedByName?.ifBlank { field("Eliminó Caja:") } ?: field("Eliminó Caja:")
                val reason = linkedSoft?.evaluationNote?.ifBlank { field("Razón:") }
                    ?: field("Razón:").ifBlank { "Sin motivo especificado" }
                val dateLabel = field("Fecha:").ifBlank { dtFmt.format(Date(alert.createdAt)) }

                CajaAdminDeletedDiscountRow(
                    id = "del_${alert.id}",
                    reportFolio = reportFolio.ifBlank { alert.id.take(8).uppercase(Locale.US) },
                    invoiceFolio = invoiceFolio,
                    boothLabel = boothLabel,
                    discountTypeLabel = discountTypeLabel,
                    amount = amount,
                    detailedByName = detailedBy,
                    deletedByName = deletedBy,
                    reason = reason,
                    deletedAtMillis = alert.createdAt,
                    dateLabel = dateLabel,
                    alertId = alert.id,
                    discountEntityId = linkedSoft?.id ?: embeddedDiscountId,
                    detailedByRoleLabel = inferredRoleLabel
                )
            }

        val orphanSoftRows = softDeletedDiscounts
            .filter { it.id !in matchedDiscountIds }
            .sortedByDescending { it.evaluatedAt ?: it.createdAt }
            .map { d ->
                val ts = d.evaluatedAt ?: d.createdAt
                val roleLabel = when (d.detailedByRoleEnum) {
                    UserRole.ROTATOR -> "Rotador"
                    UserRole.SELLER -> "Vendedor (Pago Fijo)"
                    UserRole.ADMINISTRATOR -> "Administrador"
                    else -> d.detailedByRoleLabelEs
                }
                CajaAdminDeletedDiscountRow(
                    id = "del_ent_${d.id}",
                    reportFolio = "RED-${d.id.take(6).uppercase(Locale.US)}",
                    invoiceFolio = d.invoiceFolio,
                    boothLabel = if (d.boothCode.isNotBlank()) "${d.boothCode} • ${d.boothName}" else d.boothName.ifBlank { "General Facturación" },
                    discountTypeLabel = d.discountTypeLabel.ifBlank { d.discountTypeEnum.labelEs },
                    amount = roundMoney(d.amount),
                    detailedByName = d.detailedByName.ifBlank { d.adminName },
                    deletedByName = d.evaluatedByName.ifBlank { "Caja" },
                    reason = d.evaluationNote.ifBlank { "Eliminado por Caja" },
                    deletedAtMillis = ts,
                    dateLabel = dtFmt.format(Date(ts)),
                    alertId = "",
                    discountEntityId = d.id,
                    detailedByRoleLabel = roleLabel
                )
            }

        return (alertRows + orphanSoftRows).sortedByDescending { it.deletedAtMillis }
    }

    fun generateFolio(serverNowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { this.timeZone = timeZone }
        val suffix = ((serverNowMillis % 9000L) + 1000L).toString()
        return "FCA-${dayFmt.format(Date(serverNowMillis))}-$suffix"
    }

    fun buildPrintableInvoiceReceiptLines(
        invoice: CajaAdminInvoiceEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        val tipoLabel = if (invoice.isCommissionAdmin) {
            "COMISIÓN (${"%.1f".format(Locale.US, invoice.adminCommissionPct)}% / G.Op ${"%.1f".format(Locale.US, invoice.adminOperationalExpensePct)}%)"
        } else {
            "PAGO FIJO"
        }
        return buildList {
            add("FACTURA DE COBRO — DEPTO. DE CAJA")
            add("Folio: ${invoice.invoiceFolio}")
            add("Fecha: ${dtFmt.format(Date(invoice.createdAt))}")
            add("Estado: ${invoice.statusEnum.labelEs}")
            add("--------------------------------")
            add("Administrador: ${invoice.adminName}")
            if (invoice.adminUsername.isNotBlank()) add("Usuario: @${invoice.adminUsername}")
            add("Tipo Admin: $tipoLabel")
            add("Puestos: ${invoice.boothsCount} | Vend. Com: ${invoice.commissionSellersCount} | Vend. Fijo: ${invoice.fixedSellersCount}")
            if (invoice.includedCollectionInvoiceFoliosCsv.isNotBlank()) {
                add("Facturas Puesto (${invoice.includedCollectionInvoiceIds.size}): ${invoice.includedCollectionInvoiceFoliosCsv}")
            }
            add("Sorteos Cobrados Pend.: ${invoice.includedDrawsCount}")
            add("--------------------------------")
            add("DETALLE CONTABLE DE ENTREGA:")
            add("  Total Venta Cobrada:   ${formatNetCurrency("C$", invoice.collectedSalesTotal)}")
            add("  (-) Premios Cobrados: -${formatNetCurrency("C$", invoice.collectedPrizesTotal)}")
            add("  (-) Com. Vend. Com.:  -${formatNetCurrency("C$", invoice.commissionSellersTotalAmount)}")
            if (invoice.isCommissionAdmin) {
                add("  (-) Com. Admin (${"%.1f".format(Locale.US, invoice.adminCommissionPct)}%): -${formatNetCurrency("C$", invoice.adminSalesCommissionAmount)}")
                add("  (-) Com. G.Op (${"%.1f".format(Locale.US, invoice.adminOperationalExpensePct)}%):  -${formatNetCurrency("C$", invoice.operationalExpenseCommissionAmount)}")
                if (invoice.fixedSalarySellerDiscountsTotal > 0.005) {
                    add("  (-) Desc. Vend. Fijo: -${formatNetCurrency("C$", invoice.fixedSalarySellerDiscountsTotal)}")
                }
            } else {
                add("  (-) Desc. Gastos Op.: -${formatNetCurrency("C$", invoice.operationalExpenseDiscountsTotal)}")
            }
            add("  Neto Base a Caja:      ${formatNetCurrency("C$", invoice.baseNetRequiredByCaja)}")
            if (invoice.includeReclaimedPrizes && invoice.reclaimedPrizesIncludedAmount > 0.005) {
                add("  (+) Prem. No Pagados: +${formatNetCurrency("C$", invoice.reclaimedPrizesIncludedAmount)} (${invoice.includedReclaimedPrizesCount} bol.)")
            } else if (invoice.reclaimedPrizesAvailableAmount > 0.005) {
                add("  [No Incluido] Prem. No Pag.: ${formatNetCurrency("C$", invoice.reclaimedPrizesAvailableAmount)}")
            }
            if (invoice.includeAdminLoanDeduction && invoice.adminLoanDeductedAmount > 0.005) {
                add("  (+) Cuota Préstamo:   +${formatNetCurrency("C$", invoice.adminLoanDeductedAmount)}")
                if (invoice.adminLoanDeductionDetail.isNotBlank()) {
                    add("      ${invoice.adminLoanDeductionDetail}")
                }
            }
            if (kotlin.math.abs(invoice.cajaAdjustmentAmount) > 0.005) {
                val sign = if (invoice.cajaAdjustmentAmount >= 0) "+" else ""
                add("  Ajuste Caja:          $sign${formatNetCurrency("C$", invoice.cajaAdjustmentAmount)}")
            }
            add("================================")
            add("TOTAL A ENTREGAR CAJA:  ${formatNetCurrency("C$", invoice.finalTotalRequiredByCaja)}")
            add("================================")
            add("REFERENCIA INFORMATIVA:")
            add("  Bal. Sort. Fin. No Cobr.: ${formatNetCurrency("C$", invoice.uncollectedFinishedDrawsBalance)}")
            add("  Venta Sorteos Activos:    ${formatNetCurrency("C$", invoice.activeDrawsSalesTotal)}")
            if (invoice.cajaNotes.isNotBlank()) {
                add("Nota Caja: ${invoice.cajaNotes}")
            }
            add("--------------------------------")
            add("DOBLE VERIFICACIÓN DE TRASPASO:")
            add("  Emitida Caja: ${invoice.createdByName} (${dtFmt.format(Date(invoice.createdAt))})")
            if (invoice.adminValidatedAt != null) {
                add("  Validada Admin: ${invoice.adminValidatedByName} (${dtFmt.format(Date(invoice.adminValidatedAt))})")
                if (invoice.adminValidationNote.isNotBlank()) {
                    add("  Obs. Admin: ${invoice.adminValidationNote}")
                }
            } else {
                add("  Validada Admin: PENDIENTE")
            }
            if (invoice.cajaConfirmedAt != null) {
                add("  Confirmada Caja: ${invoice.cajaConfirmedByName} (${dtFmt.format(Date(invoice.cajaConfirmedAt))})")
            } else {
                add("  Confirmada Caja: PENDIENTE")
            }
            if (invoice.digitalSignatureHash.isNotBlank()) {
                add("  Sello Digital: ${invoice.digitalSignatureHash}")
            }
            add("")
            add("FIRMAS DE RECIBIDO CONFORME:")
            add("")
            add("_______________________________")
            add("Firma Administrador: ${invoice.adminName}")
            add("")
            add("_______________________________")
            add("Firma Depto. de Caja: ${invoice.cajaConfirmedByName.ifBlank { invoice.createdByName }}")
        }
    }

    fun buildPrintableOperationalDiscountsLines(
        adminName: String,
        periodLabel: String,
        rows: List<CajaAdminOperationalDiscountRow>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        val total = roundMoney(rows.sumOf { it.amount })
        return buildList {
            add("HISTORIAL DESCUENTOS GASTOS OPERATIVOS")
            add("Administrador: $adminName")
            add("Periodo: $periodLabel")
            add("Registros: ${rows.size} | Total: ${formatNetCurrency("C$", total)}")
            add("--------------------------------")
            rows.forEach { r ->
                add("${dtFmt.format(Date(r.dateMillis))} | ${formatNetCurrency("C$", r.amount)}")
                add("  Puesto: ${r.boothName}" + if (r.boothCode.isNotBlank()) " (${r.boothCode})" else "")
                add("  Motivo: ${r.categoryLabel} — ${r.reason}")
                if (r.invoiceFolio.isNotBlank()) add("  Ref: ${r.invoiceFolio} | ${r.detailedByName}")
            }
            add("================================")
            add("TOTAL DESCUENTOS: ${formatNetCurrency("C$", total)}")
        }
    }

    const val ADMIN_DIRECT_DISCOUNT_INVOICE_ID = "ADMIN_CAJA_DIRECT"
    const val ADMIN_DIRECT_DISCOUNT_FOLIO = "DESC-ADMIN-CAJA"
    const val CAJA_FIXED_DISCOUNT_INVOICE_ID = "CAJA_FIXED_DISCOUNT"
    const val CAJA_FIXED_DISCOUNT_FOLIO = "DESC-FIJO"
    const val CAJA_FIXED_DISCOUNT_PAYMENT_INVOICE_ID = "CAJA_FIXED_DISCOUNT_PAY"
    const val AUDIT_ACTION_FIXED_DISCOUNT_CREATED = "CAJA_FIXED_DISCOUNT_CREATED"
    const val AUDIT_ACTION_FIXED_DISCOUNT_MODIFIED = "CAJA_FIXED_DISCOUNT_MODIFIED"
    const val AUDIT_ACTION_FIXED_DISCOUNT_PAID = "CAJA_FIXED_DISCOUNT_PAID"
    const val ALERT_CATEGORY_DISCOUNT_DELETED = "CAJA_DISCOUNT_DELETED_REPORT"
    const val ALERT_CATEGORY_INVOICE_DISCOUNT_CHANGE = "CAJA_INVOICE_DISCOUNT_CHANGE_REQUEST"

    fun isCajaFixedCatalogOrPayment(invoiceId: String): Boolean =
        invoiceId == CAJA_FIXED_DISCOUNT_INVOICE_ID ||
            invoiceId == CAJA_FIXED_DISCOUNT_PAYMENT_INVOICE_ID ||
            invoiceId == BoothMonthlyUtilitiesEngine.ADMIN_MONTHLY_UTILITY_PAYMENT_INVOICE_ID

    fun fixedDiscountPaymentId(fixedDiscountId: String, yearMonthKey: String): String =
        "fixpay_${fixedDiscountId}_$yearMonthKey"

    fun buildPrintableFixedDiscountModificationReportLines(
        report: FixedDiscountModificationReport,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val boothDisplay = if (report.boothCode.isNotBlank()) "${report.boothCode} • ${report.boothName}" else report.boothName
        val diffPrefix = if (report.deltaAmount >= 0.0) "+" else "-"
        return listOf(
            "REPORTE DE AUDITORÍA — MODIFICACIÓN DESCUENTO FIJO",
            "Folio Reporte: ${report.reportFolio}",
            "--------------------------------",
            "Tipo de descuento: ${report.discountTypeLabel}",
            "Puesto: $boothDisplay",
            "Administrador (Pago Fijo): ${report.adminName}",
            "--------------------------------",
            "Cantidad anterior: ${formatNetCurrency("C$", report.previousAmount)}",
            "Cantidad nueva: ${formatNetCurrency("C$", report.newAmount)}",
            "Diferencia: $diffPrefix${formatNetCurrency("C$", kotlin.math.abs(report.deltaAmount))}",
            "--------------------------------",
            "Modificado por: ${report.modifiedByName} (${report.modifiedByRoleLabel})",
            "Fecha modificación: ${dtFmt.format(Date(report.modifiedAtMillis))}",
            "Motivo: ${report.reason}",
            "================================",
            "REGISTRO PERMANENTE DE AUDITORÍA INTERNA"
        )
    }

    fun buildPrintableDeletedDiscountReportLines(
        report: DeletedBillingDiscountReport,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val boothDisplay = if (report.boothCode.isNotBlank()) "${report.boothCode} • ${report.boothName}" else report.boothName
        return buildList {
            add("REPORTE DE ELIMINACIÓN DE DESCUENTO")
            add("Folio Reporte: ${report.reportFolio}")
            add("Factura afectada: ${report.invoiceFolio}")
            add("--------------------------------")
            add("Administrador: ${report.adminName}")
            if (report.sellerName.isNotBlank()) add("Vendedor: ${report.sellerName}")
            add("Puesto: ${boothDisplay.ifBlank { "General Facturación" }}")
            add("--------------------------------")
            add("Tipo / Categoría: ${report.discountTypeLabel}")
            add("Detalle original: ${report.originalDetail.ifBlank { report.discountTypeLabel }}")
            add("Monto eliminado: ${formatNetCurrency("C$", report.amount)}")
            add("Declarado por: ${report.detailedByName} (${report.detailedByRoleLabel})")
            add("Fecha descuento: ${dtFmt.format(Date(report.originalDateMillis))}")
            add("--------------------------------")
            add("Eliminado por: ${report.deletedByName} (${report.deletedByRoleLabel})")
            add("Fecha eliminación: ${dtFmt.format(Date(report.deletedAtMillis))}")
            add("Motivo eliminación: ${report.deletionReason}")
            if (report.invoiceRecalculated && report.updatedInvoiceTotal != null) {
                add("Nuevo total factura: ${formatNetCurrency("C$", report.updatedInvoiceTotal)}")
            }
            add("================================")
            add("NOTIFICACIÓN DE PRIORIDAD ENVIADA AL ADMIN")
        }
    }
}

data class FixedDiscountModificationReport(
    val reportFolio: String,
    val discountId: String,
    val discountType: String,
    val discountTypeLabel: String,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val adminId: String,
    val adminName: String,
    val previousAmount: Double,
    val newAmount: Double,
    val deltaAmount: Double,
    val reason: String,
    val modifiedByName: String,
    val modifiedByRoleLabel: String,
    val modifiedAtMillis: Long
)
