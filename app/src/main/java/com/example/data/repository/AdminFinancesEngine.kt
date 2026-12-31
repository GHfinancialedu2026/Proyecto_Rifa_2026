package com.example.data.repository

import com.example.data.local.*
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round

enum class AdminFinancesDatePreset(val labelEs: String) {
    TODAY("Hoy"),
    WEEK_7("Semana (7d)"),
    FORTNIGHT_15("Quincena (15d)"),
    MONTH_30("Mes (30d)"),
    CURRENT_MONTH("Mes actual"),
    CUSTOM("Intervalo")
}

enum class OperationalBalanceStatus(val labelEs: String) {
    SURPLUS("Superávit Operativo"),
    DEFICIT("Déficit Operativo"),
    BALANCED("Equilibrado")
}

enum class ProjectionAchievementStatus(val labelEs: String) {
    NO_GOAL("Sin proyección configurada"),
    ACHIEVED("Proyección lograda"),
    IN_PROGRESS("En progreso (aún no lograda)"),
    NOT_ACHIEVED("Proyección no lograda")
}

data class AdminFinanceShiftRow(
    val drawId: String,
    val drawName: String,
    val cutoffTime: String,
    val totalSales: Double,
    val ticketsCount: Int,
    val shiftOccurrencesCount: Int,
    val averageSalesPerOccurrence: Double,
    val shareOfSalesPct: Double
)

data class AdminFinanceBoothRow(
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val sellerName: String,
    val isBoothActive: Boolean,
    val totalSales: Double,
    val ticketsCount: Int,
    val shiftOccurrencesCount: Int,
    val dailyAverageSales: Double,
    val averageSalesPerShift: Double,
    val prizesWonAmount: Double,
    val generatedSalesCommission: Double,
    val generatedOperationalCommission: Double,
    val totalDiscountsAmount: Double,
    val discountsCount: Int,
    val operationalBalance: Double,
    val netAdminPayContribution: Double
)

data class AdminFinanceDiscountCategoryRow(
    val discountType: InvoiceDiscountType,
    val labelEs: String,
    val totalAmount: Double,
    val count: Int,
    val shareOfDiscountsPct: Double
)

data class AdminFinancesReport(
    val adminId: String,
    val adminName: String,
    val isCommissionAdmin: Boolean,
    val adminCommissionPct: Double,
    val adminOperationalPct: Double,
    val fixedSalaryReference: Double,
    val fixedSalaryLabel: String,
    val rangeStartDateKey: String,
    val rangeEndDateKey: String,
    val rangeStartDisplay: String,
    val rangeEndDisplay: String,
    val analysisDaysCount: Int,
    val selectedBoothId: String?,
    val selectedBoothLabel: String,
    val boothsIncludedCount: Int,
    // Sales & Averages
    val totalSales: Double,
    val totalTicketsCount: Int,
    val uniqueFoliosCount: Int,
    val averageTicketAmount: Double,
    val dailyAverageSales: Double,
    val averageSalesPerBooth: Double,
    val averageDailySalesPerBooth: Double,
    val totalShiftOccurrencesCount: Int,
    val averageSalesPerShift: Double,
    // Prizes & Net Sales
    val totalPrizesWon: Double,
    val totalPrizesPaid: Double,
    val totalPrizesPending: Double,
    val netSalesAfterPrizes: Double,
    val prizeToSalesRatioPct: Double,
    // Admin Earnings & Operational Balance
    val generatedSalesCommissionPay: Double,
    val generatedOperationalCommission: Double,
    val grossCombinedEarnings: Double,
    val totalDiscountsAmount: Double,
    val sellerDiscountsAmount: Double,
    val adminDiscountsAmount: Double,
    val totalDiscountsCount: Int,
    /** Signed: `generatedOperationalCommission - totalDiscountsAmount`. */
    val operationalBalance: Double,
    val operationalBalanceStatus: OperationalBalanceStatus,
    /** Percentage of operational commission consumed by discounts (can exceed 100% in deficit). */
    val operationalConsumptionPct: Double,
    /**
     * Exact net pay for the Administrator after applying operational balance:
     * - If operationalBalance < 0 (deficit): loss is deducted from generatedSalesCommissionPay.
     * - If operationalBalance > 0 (surplus): surplus is added to generatedSalesCommissionPay.
     * Algebraically: `generatedSalesCommissionPay + operationalBalance`.
     */
    val netFinalAdminPay: Double,
    val netAdminMarginOnSalesPct: Double,
    val discountToSalesRatioPct: Double,
    // Collection Cashflow in Period
    val invoicesInPeriodCount: Int,
    val confirmedCollectedAmount: Double,
    val pendingConfirmAmount: Double,
    val pendingSellerPaymentAmount: Double,
    val deliveredToTreasuryAmount: Double,
    // Projection Achievement Detail
    val projectionReport: AdminProjectionsReport,
    val projectionStatus: ProjectionAchievementStatus,
    val projectionAchievedPct: Double,
    val projectionShortfallOrSurplusAmount: Double,
    // Breakdowns
    val shiftRows: List<AdminFinanceShiftRow>,
    val boothRows: List<AdminFinanceBoothRow>,
    val discountCategoryRows: List<AdminFinanceDiscountCategoryRow>
)

/**
 * Pure domain calculation engine for the Administrator's dedicated "Finanzas" workspace.
 * Computes:
 * - Sales commission pay & operational expense commission over any date range and booth selection
 * - General sales details, average sales per booth, and average sales per shift/draw
 * - Operational commission vs total discounts balance, adjusting net Admin pay automatically
 *   (deficit subtracted from sales commission pay; surplus added to sales commission pay)
 * - Collection cashflow health & discount category breakdown
 * - Projection goal achievement status & percentage linked directly to [AdminProjectionsEngine]
 */
object AdminFinancesEngine {

    private fun roundMoney(value: Double): Double = round(value * 100.0) / 100.0

    fun resolvePresetRange(
        preset: AdminFinancesDatePreset,
        customStartKey: String,
        customEndKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): Pair<String, String> {
        val mapped = when (preset) {
            AdminFinancesDatePreset.TODAY -> ProjectionsDateRangePreset.TODAY
            AdminFinancesDatePreset.WEEK_7 -> ProjectionsDateRangePreset.LAST_7_DAYS
            AdminFinancesDatePreset.FORTNIGHT_15 -> ProjectionsDateRangePreset.LAST_15_DAYS
            AdminFinancesDatePreset.MONTH_30 -> ProjectionsDateRangePreset.LAST_30_DAYS
            AdminFinancesDatePreset.CURRENT_MONTH -> ProjectionsDateRangePreset.CURRENT_MONTH
            AdminFinancesDatePreset.CUSTOM -> ProjectionsDateRangePreset.CUSTOM
        }
        return AdminProjectionsEngine.resolvePresetRange(
            preset = mapped,
            customStartKey = customStartKey,
            customEndKey = customEndKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    fun buildReport(
        admin: UserEntity,
        tenantId: String,
        scopedBooths: List<BoothEntity>,
        users: List<UserEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        collectionInvoices: List<CollectionInvoiceEntity>,
        collectionDiscounts: List<CollectionInvoiceDiscountEntity>,
        rangeStartDateKey: String,
        rangeEndDateKey: String,
        selectedBoothId: String? = null,
        goalConfig: AdminProjectionGoalConfig,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): AdminFinancesReport {
        val (cleanStart, cleanEnd) = if (rangeStartDateKey <= rangeEndDateKey) {
            rangeStartDateKey to rangeEndDateKey
        } else {
            rangeEndDateKey to rangeStartDateKey
        }
        val rangeStartMs = AdminProjectionsEngine.dayStartMillis(cleanStart, timeZone)
        val rangeEndMs = AdminProjectionsEngine.dayEndMillis(cleanEnd, timeZone)
        val analysisDays = AdminProjectionsEngine.daysBetweenInclusive(cleanStart, cleanEnd, timeZone)

        val allAdminBooths = scopedBooths
            .filter { it.tenantId == tenantId && (it.adminId == admin.id || admin.roleEnum.isExecutive) }
            .sortedBy { it.name.lowercase(Locale.US) }

        val targetBooths = if (selectedBoothId != null) {
            allAdminBooths.filter { it.id == selectedBoothId }
        } else {
            allAdminBooths
        }
        val targetBoothIds = targetBooths.map { it.id }.toSet()
        val selectedBoothLabel = if (selectedBoothId == null) {
            "Todos los puestos (${allAdminBooths.size})"
        } else {
            targetBooths.firstOrNull()?.name ?: "Puesto seleccionado"
        }

        val usersById = users.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }

        val isCommissionAdmin = admin.compEnum == CompensationType.PERCENTAGE
        val adminCommissionPct = if (isCommissionAdmin) admin.commissionPct.coerceAtLeast(0.0) else 0.0
        val adminOperationalPct = admin.operationalExpensePct.coerceAtLeast(0.0)
        val fixedSalaryReference = when {
            isCommissionAdmin -> 0.0
            admin.isBiweeklyFixedSalary -> admin.biweeklyFixedSalary.coerceAtLeast(0.0)
            else -> admin.monthlyFixedSalary.coerceAtLeast(0.0)
        }
        val fixedSalaryLabel = if (admin.isBiweeklyFixedSalary) "Salario Fijo Quincenal" else "Salario Fijo Mensual"

        // 1. Valid tickets in date range & selected booth(s)
        val rangeTickets = tickets.filter { t ->
            !t.isVoided &&
                !t.isPosDraft &&
                t.tenantId == tenantId &&
                t.boothId in targetBoothIds &&
                t.createdAt in rangeStartMs..rangeEndMs
        }

        // 2. Discounts in date range & selected booth(s)
        val rangeDiscounts = collectionDiscounts.filter { d ->
            val inBoothScope = d.boothId in targetBoothIds &&
                (d.adminId == admin.id || admin.roleEnum.isExecutive)
            val inDateScope = if (d.discountDateMillis > 0L) {
                d.discountDateMillis in rangeStartMs..rangeEndMs
            } else {
                d.discountDateKey >= cleanStart && d.discountDateKey <= cleanEnd
            }
            inBoothScope && inDateScope
        }

        // 3. Collection invoices in date range & selected booth(s)
        val rangeInvoices = collectionInvoices.filter { inv ->
            inv.tenantId == tenantId &&
                inv.boothId in targetBoothIds &&
                (inv.adminId == admin.id || admin.roleEnum.isExecutive) &&
                inv.createdAt in rangeStartMs..rangeEndMs
        }

        val totalSales = roundMoney(rangeTickets.sumOf { it.amount })
        val totalTicketsCount = rangeTickets.size
        val uniqueFoliosCount = rangeTickets.map { it.ticketFolioUuid }.distinct().size
        val averageTicketAmount = if (totalTicketsCount > 0) roundMoney(totalSales / totalTicketsCount.toDouble()) else 0.0
        val dailyAverageSales = roundMoney(totalSales / analysisDays.toDouble())

        val boothsDivisor = targetBooths.size.coerceAtLeast(1)
        val averageSalesPerBooth = roundMoney(totalSales / boothsDivisor.toDouble())
        val averageDailySalesPerBooth = roundMoney(dailyAverageSales / boothsDivisor.toDouble())

        // Distinct shift occurrences across the selected range: (dayKey, drawId)
        val shiftOccurrenceKeys = rangeTickets
            .map { AdminProjectionsEngine.dayKeyOf(it.createdAt, timeZone) to it.drawId }
            .distinct()
        val totalShiftOccurrencesCount = shiftOccurrenceKeys.size
        val averageSalesPerShift = if (totalShiftOccurrencesCount > 0) {
            roundMoney(totalSales / totalShiftOccurrencesCount.toDouble())
        } else {
            0.0
        }

        // Prizes summary
        val totalPrizesWon = roundMoney(rangeTickets.sumOf { it.prizeAmount.coerceAtLeast(0.0) })
        val totalPrizesPaid = roundMoney(
            rangeTickets
                .filter { it.isPrizePaid || it.prizePayoutStatusEnum == PrizePayoutStatus.PAID }
                .sumOf { if (it.prizePaidAmount > 0.005) it.prizePaidAmount else it.prizeAmount.coerceAtLeast(0.0) }
        )
        val totalPrizesPending = roundMoney((totalPrizesWon - totalPrizesPaid).coerceAtLeast(0.0))
        val netSalesAfterPrizes = roundMoney(totalSales - totalPrizesWon)
        val prizeToSalesRatioPct = if (totalSales > 0.005) roundMoney((totalPrizesWon / totalSales) * 100.0) else 0.0

        // Admin Earnings & Operational Balance
        val generatedSalesCommissionPay = roundMoney(totalSales * (adminCommissionPct / 100.0))
        val generatedOperationalCommission = roundMoney(totalSales * (adminOperationalPct / 100.0))
        val grossCombinedEarnings = roundMoney(generatedSalesCommissionPay + generatedOperationalCommission)

        val totalDiscountsAmount = roundMoney(rangeDiscounts.sumOf { it.amount.coerceAtLeast(0.0) })
        val sellerDiscountsAmount = roundMoney(
            rangeDiscounts.filter { it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount.coerceAtLeast(0.0) }
        )
        val adminDiscountsAmount = roundMoney(
            rangeDiscounts.filter { !it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount.coerceAtLeast(0.0) }
        )
        val totalDiscountsCount = rangeDiscounts.size

        val operationalBalance = roundMoney(generatedOperationalCommission - totalDiscountsAmount)
        val operationalBalanceStatus = when {
            operationalBalance > 0.005 -> OperationalBalanceStatus.SURPLUS
            operationalBalance < -0.005 -> OperationalBalanceStatus.DEFICIT
            else -> OperationalBalanceStatus.BALANCED
        }
        val operationalConsumptionPct = when {
            generatedOperationalCommission > 0.005 -> roundMoney((totalDiscountsAmount / generatedOperationalCommission) * 100.0)
            totalDiscountsAmount > 0.005 -> 100.0
            else -> 0.0
        }

        // Core rule:
        // - If operationalBalance < 0 (deficit): deducted from sales commission pay
        // - If operationalBalance > 0 (surplus): added to sales commission pay
        val netFinalAdminPay = roundMoney(generatedSalesCommissionPay + operationalBalance)
        val netAdminMarginOnSalesPct = if (totalSales > 0.005) {
            roundMoney((netFinalAdminPay / totalSales) * 100.0)
        } else {
            0.0
        }
        val discountToSalesRatioPct = if (totalSales > 0.005) {
            roundMoney((totalDiscountsAmount / totalSales) * 100.0)
        } else {
            0.0
        }

        // Collection cashflow in range
        val confirmedCollectedAmount = roundMoney(
            rangeInvoices
                .filter {
                    it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED ||
                        it.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY
                }
                .sumOf { it.adminCashInflowAmount }
        )
        val pendingConfirmAmount = roundMoney(
            rangeInvoices
                .filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM }
                .sumOf { it.adminCashInflowAmount }
        )
        val pendingSellerPaymentAmount = roundMoney(
            rangeInvoices
                .filter { it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION }
                .sumOf { it.finalPayableAmount }
        )
        val deliveredToTreasuryAmount = roundMoney(
            rangeInvoices
                .filter { it.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY }
                .sumOf { it.adminCashInflowAmount }
        )

        // Shift / Draw breakdown
        val shiftRows = rangeTickets
            .groupBy { it.drawId }
            .map { (drawId, drawTickets) ->
                val draw = drawsById[drawId]
                val drawSales = roundMoney(drawTickets.sumOf { it.amount })
                val occurrences = drawTickets
                    .map { AdminProjectionsEngine.dayKeyOf(it.createdAt, timeZone) }
                    .distinct()
                    .size
                    .coerceAtLeast(1)
                AdminFinanceShiftRow(
                    drawId = drawId,
                    drawName = draw?.name?.ifBlank { "Turno $drawId" } ?: "Turno ${drawId.take(6)}",
                    cutoffTime = draw?.cutoffTime.orEmpty(),
                    totalSales = drawSales,
                    ticketsCount = drawTickets.size,
                    shiftOccurrencesCount = occurrences,
                    averageSalesPerOccurrence = roundMoney(drawSales / occurrences.toDouble()),
                    shareOfSalesPct = if (totalSales > 0.005) roundMoney((drawSales / totalSales) * 100.0) else 0.0
                )
            }
            .sortedByDescending { it.totalSales }

        // Per-booth breakdown
        val ticketsByBooth = rangeTickets.groupBy { it.boothId }
        val discountsByBooth = rangeDiscounts.groupBy { it.boothId }
        val boothRows = targetBooths.map { booth ->
            val bTickets = ticketsByBooth[booth.id].orEmpty()
            val bDiscounts = discountsByBooth[booth.id].orEmpty()
            val bSales = roundMoney(bTickets.sumOf { it.amount })
            val bPrizes = roundMoney(bTickets.sumOf { it.prizeAmount.coerceAtLeast(0.0) })
            val bShiftOccurrences = bTickets
                .map { AdminProjectionsEngine.dayKeyOf(it.createdAt, timeZone) to it.drawId }
                .distinct()
                .size
            val bDailyAvg = roundMoney(bSales / analysisDays.toDouble())
            val bShiftAvg = if (bShiftOccurrences > 0) roundMoney(bSales / bShiftOccurrences.toDouble()) else 0.0
            val bSalesComm = roundMoney(bSales * (adminCommissionPct / 100.0))
            val bOperComm = roundMoney(bSales * (adminOperationalPct / 100.0))
            val bDiscTotal = roundMoney(bDiscounts.sumOf { it.amount.coerceAtLeast(0.0) })
            val bOperBalance = roundMoney(bOperComm - bDiscTotal)
            val bNetContribution = roundMoney(bSalesComm + bOperBalance)
            val seller = usersById[booth.assignedSellerId]
            AdminFinanceBoothRow(
                boothId = booth.id,
                boothName = booth.name,
                boothCode = booth.boothCode,
                sellerName = seller?.fullName?.ifBlank { "Sin vendedor" } ?: "Sin vendedor",
                isBoothActive = !booth.isSuspended,
                totalSales = bSales,
                ticketsCount = bTickets.size,
                shiftOccurrencesCount = bShiftOccurrences,
                dailyAverageSales = bDailyAvg,
                averageSalesPerShift = bShiftAvg,
                prizesWonAmount = bPrizes,
                generatedSalesCommission = bSalesComm,
                generatedOperationalCommission = bOperComm,
                totalDiscountsAmount = bDiscTotal,
                discountsCount = bDiscounts.size,
                operationalBalance = bOperBalance,
                netAdminPayContribution = bNetContribution
            )
        }.sortedByDescending { it.totalSales }

        // Discount category breakdown
        val discountCategoryRows = rangeDiscounts
            .groupBy { it.discountTypeEnum }
            .map { (type, list) ->
                val catTotal = roundMoney(list.sumOf { it.amount.coerceAtLeast(0.0) })
                AdminFinanceDiscountCategoryRow(
                    discountType = type,
                    labelEs = type.labelEs,
                    totalAmount = catTotal,
                    count = list.size,
                    shareOfDiscountsPct = if (totalDiscountsAmount > 0.005) {
                        roundMoney((catTotal / totalDiscountsAmount) * 100.0)
                    } else {
                        0.0
                    }
                )
            }
            .sortedByDescending { it.totalAmount }

        // Projection Achievement Detail (reuses authoritative AdminProjectionsEngine)
        val projectionReport = AdminProjectionsEngine.buildReport(
            admin = admin,
            tenantId = tenantId,
            scopedBooths = allAdminBooths,
            users = users,
            tickets = tickets,
            rangeStartDateKey = cleanStart,
            rangeEndDateKey = cleanEnd,
            goalConfig = goalConfig,
            searchQuery = "",
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val projectionAchievedPct = projectionReport.goalProgressPct
        val projectionStatus = when {
            !projectionReport.hasActiveGoal -> ProjectionAchievementStatus.NO_GOAL
            projectionAchievedPct + 0.005 >= 100.0 -> ProjectionAchievementStatus.ACHIEVED
            projectionReport.remainingDaysInGoal > 0 -> ProjectionAchievementStatus.IN_PROGRESS
            else -> ProjectionAchievementStatus.NOT_ACHIEVED
        }
        val projectionShortfallOrSurplusAmount = if (projectionReport.hasActiveGoal) {
            roundMoney(projectionReport.actualEarnedInGoalWindow - projectionReport.targetPaymentAmount)
        } else {
            0.0
        }

        return AdminFinancesReport(
            adminId = admin.id,
            adminName = admin.fullName,
            isCommissionAdmin = isCommissionAdmin,
            adminCommissionPct = adminCommissionPct,
            adminOperationalPct = adminOperationalPct,
            fixedSalaryReference = fixedSalaryReference,
            fixedSalaryLabel = fixedSalaryLabel,
            rangeStartDateKey = cleanStart,
            rangeEndDateKey = cleanEnd,
            rangeStartDisplay = AdminProjectionsEngine.formatDisplayDate(cleanStart),
            rangeEndDisplay = AdminProjectionsEngine.formatDisplayDate(cleanEnd),
            analysisDaysCount = analysisDays,
            selectedBoothId = selectedBoothId,
            selectedBoothLabel = selectedBoothLabel,
            boothsIncludedCount = targetBooths.size,
            totalSales = totalSales,
            totalTicketsCount = totalTicketsCount,
            uniqueFoliosCount = uniqueFoliosCount,
            averageTicketAmount = averageTicketAmount,
            dailyAverageSales = dailyAverageSales,
            averageSalesPerBooth = averageSalesPerBooth,
            averageDailySalesPerBooth = averageDailySalesPerBooth,
            totalShiftOccurrencesCount = totalShiftOccurrencesCount,
            averageSalesPerShift = averageSalesPerShift,
            totalPrizesWon = totalPrizesWon,
            totalPrizesPaid = totalPrizesPaid,
            totalPrizesPending = totalPrizesPending,
            netSalesAfterPrizes = netSalesAfterPrizes,
            prizeToSalesRatioPct = prizeToSalesRatioPct,
            generatedSalesCommissionPay = generatedSalesCommissionPay,
            generatedOperationalCommission = generatedOperationalCommission,
            grossCombinedEarnings = grossCombinedEarnings,
            totalDiscountsAmount = totalDiscountsAmount,
            sellerDiscountsAmount = sellerDiscountsAmount,
            adminDiscountsAmount = adminDiscountsAmount,
            totalDiscountsCount = totalDiscountsCount,
            operationalBalance = operationalBalance,
            operationalBalanceStatus = operationalBalanceStatus,
            operationalConsumptionPct = operationalConsumptionPct,
            netFinalAdminPay = netFinalAdminPay,
            netAdminMarginOnSalesPct = netAdminMarginOnSalesPct,
            discountToSalesRatioPct = discountToSalesRatioPct,
            invoicesInPeriodCount = rangeInvoices.size,
            confirmedCollectedAmount = confirmedCollectedAmount,
            pendingConfirmAmount = pendingConfirmAmount,
            pendingSellerPaymentAmount = pendingSellerPaymentAmount,
            deliveredToTreasuryAmount = deliveredToTreasuryAmount,
            projectionReport = projectionReport,
            projectionStatus = projectionStatus,
            projectionAchievedPct = projectionAchievedPct,
            projectionShortfallOrSurplusAmount = projectionShortfallOrSurplusAmount,
            shiftRows = shiftRows,
            boothRows = boothRows,
            discountCategoryRows = discountCategoryRows
        )
    }
}
