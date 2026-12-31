package com.example.data.repository

import com.example.data.local.*
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

enum class GOperatDatePreset(val labelEs: String) {
    FORTNIGHT_15("Quince días"),
    MONTH_30("Mes"),
    WEEK_7("Semana"),
    CUSTOM("Intervalo de fechas")
}

data class GOperatDiscountCategorySummary(
    val discountType: InvoiceDiscountType,
    val labelEs: String,
    val totalAmount: Double,
    val count: Int,
    val sharePct: Double
)

data class GOperatBoothRow(
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val sellerName: String,
    val isBoothActive: Boolean,
    val totalSales: Double,
    val ticketsCount: Int,
    val operationalCommissionPct: Double,
    val generatedOperationalCommission: Double,
    val discountsAmount: Double,
    val discountsCount: Int,
    val paperRollConsumedCm: Double,
    val paperRollConsumedRolls: Double,
    val paperRollUnitCost: Double,
    val paperRollConsumedCost: Double,
    val paperRollPrintEventsCount: Int,
    val paperRollDistributedRolls: Int,
    val paperRollDistributedCost: Double,
    val utileriaExpensesAmount: Double,
    val utileriaExpensesCount: Int,
    val totalOperationalExpenses: Double,
    /** Real operational expenses expressed as % of this booth's sales (compare vs operationalCommissionPct). */
    val expenseToSalesPct: Double,
    /** Percentage of generated operational commission consumed by this booth's expenses (>100% = loss). */
    val commissionConsumedPct: Double,
    /** Signed balance: `generatedOperationalCommission - totalOperationalExpenses`. Negative = loss. */
    val operationalBalance: Double,
    val isLoss: Boolean,
    val remainingRollsInBooth: Double,
    val isLowPaperAlert: Boolean,
    val isPaperConfigured: Boolean,
    val paperStockLevel: PaperRollStockLevel
)

data class GOperatReport(
    val adminId: String,
    val adminName: String,
    val isCommissionAdmin: Boolean,
    val operationalCommissionPct: Double,
    val rangeStartDateKey: String,
    val rangeEndDateKey: String,
    val rangeStartDisplay: String,
    val rangeEndDisplay: String,
    val analysisDaysCount: Int,
    val selectedBoothId: String?,
    val selectedBoothLabel: String,
    val boothsIncludedCount: Int,
    // Sales & Operational Commission
    val totalSales: Double,
    val totalTicketsCount: Int,
    val generatedOperationalCommission: Double,
    // Expense Breakdown
    val totalDiscountsAmount: Double,
    val sellerDiscountsAmount: Double,
    val adminDiscountsAmount: Double,
    val totalDiscountsCount: Int,
    val totalPaperRollConsumedCm: Double,
    val totalPaperRollConsumedRolls: Double,
    val totalPaperRollConsumedCost: Double,
    val totalPaperRollPrintEventsCount: Int,
    val totalPaperRollDistributedRolls: Int,
    val totalPaperRollDistributedCost: Double,
    val totalUtileriaExpensesAmount: Double,
    val totalUtileriaExpensesCount: Int,
    val totalOperationalExpenses: Double,
    // Operational Balance & Ratios
    val operationalBalance: Double,
    val isNegativeBalance: Boolean,
    val isPositiveBalance: Boolean,
    val expenseToSalesPct: Double,
    val commissionConsumedPct: Double,
    // Booth Health Counts
    val lossBoothsCount: Int,
    val surplusBoothsCount: Int,
    val lowPaperBoothsCount: Int,
    val totalRemainingRollsInBooths: Double,
    // Detailed Rows & Lists
    val boothRows: List<GOperatBoothRow>,
    val discountCategoryRows: List<GOperatDiscountCategorySummary>,
    val filteredDiscounts: List<CollectionInvoiceDiscountEntity>,
    val rollLogsInPeriod: List<PaperRollConsumptionLogEntity>,
    val rollDistributionsInPeriod: List<AdminPaperRollDistributionLogEntity>,
    val utileriaExpensesInPeriod: List<AdminUtileriaExpenseEntity>
)

/**
 * Pure domain calculation engine for the Administrator's "G-Operat" department menu.
 * Aggregates booth sales, operational expense commission, invoice discounts,
 * physical thermal paper roll consumption & distributions, and admin utilería expenses
 * across Semana, Quince días, Mes, and custom date intervals, identifying booths in loss.
 */
object AdminGOperatEngine {

    private const val DEFAULT_ROLL_LENGTH_CM = 1500.0

    fun resolvePresetRange(
        preset: GOperatDatePreset,
        customStartKey: String,
        customEndKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone,
        selectedYear: Int = -1,
        selectedMonthZeroBased: Int = -1,
        fortnightHalf: Int = 0,
        weekAnchorDayKey: String = ""
    ): Pair<String, String> {
        val todayKey = AdminProjectionsEngine.dayKeyOf(serverNowMillis, timeZone)
        val baseCal = java.util.Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
        }
        val effectiveYear = if (selectedYear > 0) selectedYear else baseCal.get(java.util.Calendar.YEAR)
        val effectiveMonth = if (selectedMonthZeroBased in 0..11) selectedMonthZeroBased else baseCal.get(java.util.Calendar.MONTH)
        val effectiveHalf = if (fortnightHalf == 1 || fortnightHalf == 2) {
            fortnightHalf
        } else {
            if (baseCal.get(java.util.Calendar.DAY_OF_MONTH) <= 15) 1 else 2
        }

        val monthCal = java.util.Calendar.getInstance(timeZone).apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.YEAR, effectiveYear)
            set(java.util.Calendar.MONTH, effectiveMonth)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val lastDayOfMonth = monthCal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)

        fun dayKeyOf(year: Int, monthZero: Int, day: Int): String =
            String.format(Locale.US, "%04d-%02d-%02d", year, monthZero + 1, day)

        return when (preset) {
            GOperatDatePreset.FORTNIGHT_15 -> {
                if (effectiveHalf == 1) {
                    dayKeyOf(effectiveYear, effectiveMonth, 1) to dayKeyOf(effectiveYear, effectiveMonth, 15)
                } else {
                    dayKeyOf(effectiveYear, effectiveMonth, 16) to dayKeyOf(effectiveYear, effectiveMonth, lastDayOfMonth)
                }
            }
            GOperatDatePreset.MONTH_30 -> {
                dayKeyOf(effectiveYear, effectiveMonth, 1) to dayKeyOf(effectiveYear, effectiveMonth, lastDayOfMonth)
            }
            GOperatDatePreset.WEEK_7 -> {
                val anchorKey = weekAnchorDayKey.ifBlank { todayKey }
                val anchorStartMs = AdminProjectionsEngine.dayStartMillis(anchorKey, timeZone)
                val weekCal = java.util.Calendar.getInstance(timeZone).apply {
                    timeInMillis = anchorStartMs
                }
                val dow = weekCal.get(java.util.Calendar.DAY_OF_WEEK)
                val offsetFromMonday = when (dow) {
                    java.util.Calendar.SUNDAY -> -6
                    else -> java.util.Calendar.MONDAY - dow
                }
                weekCal.add(java.util.Calendar.DAY_OF_MONTH, offsetFromMonday)
                val weekStart = AdminProjectionsEngine.dayKeyOf(weekCal.timeInMillis, timeZone)
                weekCal.add(java.util.Calendar.DAY_OF_MONTH, 6)
                val weekEnd = AdminProjectionsEngine.dayKeyOf(weekCal.timeInMillis, timeZone)
                weekStart to weekEnd
            }
            GOperatDatePreset.CUSTOM -> {
                val s = customStartKey.ifBlank { todayKey }
                val e = customEndKey.ifBlank { todayKey }
                if (s <= e) s to e else e to s
            }
        }
    }

    fun buildReport(
        admin: UserEntity,
        tenantId: String,
        scopedBooths: List<BoothEntity>,
        users: List<UserEntity>,
        tickets: List<TicketSaleEntity>,
        collectionDiscounts: List<CollectionInvoiceDiscountEntity>,
        boothPaperRollConfigs: List<BoothPaperRollConfigEntity>,
        paperRollConsumptionLogs: List<PaperRollConsumptionLogEntity>,
        adminPaperRollDistributions: List<AdminPaperRollDistributionLogEntity>,
        adminUtileriaExpenses: List<AdminUtileriaExpenseEntity>,
        rangeStartDateKey: String,
        rangeEndDateKey: String,
        selectedBoothId: String?,
        timeZone: TimeZone
    ): GOperatReport {
        val normalizedStart = if (rangeStartDateKey <= rangeEndDateKey) rangeStartDateKey else rangeEndDateKey
        val normalizedEnd = if (rangeStartDateKey <= rangeEndDateKey) rangeEndDateKey else rangeStartDateKey
        val rangeStartMs = AdminProjectionsEngine.dayStartMillis(normalizedStart, timeZone)
        val rangeEndMs = AdminProjectionsEngine.dayEndMillis(normalizedEnd, timeZone)
        val analysisDaysCount = AdminProjectionsEngine.daysBetweenInclusive(normalizedStart, normalizedEnd, timeZone)

        val adminBooths = scopedBooths
            .filter { it.tenantId == tenantId && (it.adminId == admin.id || admin.roleEnum.isExecutive) }
            .sortedBy { it.name.lowercase(Locale.US) }

        val includedBooths = if (!selectedBoothId.isNullOrBlank()) {
            adminBooths.filter { it.id == selectedBoothId }
        } else {
            adminBooths
        }
        val includedBoothIds = includedBooths.map { it.id }.toSet()
        val usersById = users.associateBy { it.id }
        val configsByBoothId = boothPaperRollConfigs.associateBy { it.boothId }

        val selectedBoothLabel = if (!selectedBoothId.isNullOrBlank()) {
            includedBooths.firstOrNull()?.let { b ->
                val codePart = b.boothCode.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                "${b.name}$codePart"
            } ?: "Puesto seleccionado"
        } else {
            "Todos los puestos (${includedBooths.size})"
        }

        val operationalPct = admin.operationalExpensePct.coerceAtLeast(0.0)

        // 1. Valid tickets in date range & booth scope
        val validTickets = tickets.filter { ticket ->
            !ticket.isVoided &&
                !ticket.isPosDraft &&
                ticket.tenantId == tenantId &&
                ticket.boothId in includedBoothIds &&
                ticket.createdAt in rangeStartMs..rangeEndMs
        }
        val ticketsByBooth = validTickets.groupBy { it.boothId }

        // 2. Discounts in date range & booth scope
        val filteredDiscounts = collectionDiscounts.filter { d ->
            val effectiveKey = d.discountDateKey.ifBlank {
                AdminProjectionsEngine.dayKeyOf(d.discountDateMillis, timeZone)
            }
            d.tenantId == tenantId &&
                d.boothId in includedBoothIds &&
                effectiveKey >= normalizedStart &&
                effectiveKey <= normalizedEnd
        }.sortedWith(
            compareByDescending<CollectionInvoiceDiscountEntity> { it.discountDateMillis }
                .thenByDescending { it.createdAt }
        )
        val discountsByBooth = filteredDiscounts.groupBy { it.boothId }

        // 3. Paper roll consumption logs & distributions in period
        val rollLogsInPeriod = paperRollConsumptionLogs.filter { log ->
            log.boothId in includedBoothIds &&
                AdminProjectionsEngine.dayKeyOf(log.createdAt, timeZone).let { dk ->
                    dk >= normalizedStart && dk <= normalizedEnd
                }
        }.sortedByDescending { it.createdAt }
        val rollLogsByBooth = rollLogsInPeriod.groupBy { it.boothId }

        val rollDistributionsInPeriod = adminPaperRollDistributions.filter { dist ->
            dist.boothId in includedBoothIds &&
                AdminProjectionsEngine.dayKeyOf(dist.createdAt, timeZone).let { dk ->
                    dk >= normalizedStart && dk <= normalizedEnd
                }
        }.sortedByDescending { it.createdAt }
        val rollDistsByBooth = rollDistributionsInPeriod.groupBy { it.boothId }
        val allRollDistsByBooth = adminPaperRollDistributions.groupBy { it.boothId }

        // 4. Utilería expenses in period
        val utileriaInPeriod = adminUtileriaExpenses.filter { exp ->
            val effectiveKey = exp.expenseDateKey.ifBlank {
                AdminProjectionsEngine.dayKeyOf(exp.expenseDateMillis, timeZone)
            }
            exp.tenantId == tenantId &&
                exp.boothId in includedBoothIds &&
                effectiveKey >= normalizedStart &&
                effectiveKey <= normalizedEnd
        }.sortedWith(
            compareByDescending<AdminUtileriaExpenseEntity> { it.expenseDateMillis }
                .thenByDescending { it.createdAt }
        )
        val utileriaByBooth = utileriaInPeriod.groupBy { it.boothId }

        // Fallback average roll unit cost from any known booth config or distribution
        val globalFallbackRollUnitCost = boothPaperRollConfigs
            .map { it.unitCostPerRoll }
            .filter { it > 0.0 }
            .average()
            .takeIf { !it.isNaN() }
            ?: adminPaperRollDistributions
                .map { it.unitCostPerRoll }
                .filter { it > 0.0 }
                .average()
                .takeIf { !it.isNaN() }
            ?: 0.0

        // 5. Build per-booth rows
        val boothRows = includedBooths.map { booth ->
            val bTickets = ticketsByBooth[booth.id].orEmpty()
            val bSales = round2(bTickets.sumOf { it.amount })
            val bOpComm = round2(bSales * operationalPct / 100.0)

            val bDiscounts = discountsByBooth[booth.id].orEmpty()
            val bDiscountsAmt = round2(bDiscounts.sumOf { it.amount })

            val cfg = configsByBoothId[booth.id]
            val paperStatus = PaperRollConsumptionEngine.computeBoothPaperStatus(
                boothId = booth.id,
                boothName = booth.name,
                config = cfg,
                logs = paperRollConsumptionLogs
            )

            val bRollLogs = rollLogsByBooth[booth.id].orEmpty()
            val bConsumedCm = round2(bRollLogs.sumOf { it.printedCm })
            val rollLengthCm = cfg?.rollLengthCm?.takeIf { it > 0.0 } ?: DEFAULT_ROLL_LENGTH_CM
            val bConsumedRolls = bConsumedCm / rollLengthCm
            val bUnitCost = cfg?.unitCostPerRoll?.takeIf { it > 0.0 }
                ?: allRollDistsByBooth[booth.id]?.maxByOrNull { it.createdAt }?.unitCostPerRoll?.takeIf { it > 0.0 }
                ?: globalFallbackRollUnitCost
            val bConsumedCost = round2(bConsumedRolls * bUnitCost)

            val bDists = rollDistsByBooth[booth.id].orEmpty()
            val bDistRolls = bDists.sumOf { it.quantityRolls }
            val bDistCost = round2(bDists.sumOf { it.totalCost })

            val bUtileria = utileriaByBooth[booth.id].orEmpty()
            val bUtileriaAmt = round2(bUtileria.sumOf { it.amount })

            val bTotalExpenses = round2(bDiscountsAmt + bConsumedCost + bUtileriaAmt)
            val bBalance = round2(bOpComm - bTotalExpenses)
            val bIsLoss = bBalance < -0.005

            val bExpenseToSalesPct = if (bSales > 0.0) (bTotalExpenses / bSales) * 100.0 else 0.0
            val bCommConsumedPct = when {
                bOpComm > 0.0 -> (bTotalExpenses / bOpComm) * 100.0
                bTotalExpenses > 0.0 -> 100.0
                else -> 0.0
            }

            val sellerName = booth.assignedSellerId?.let { usersById[it]?.fullName } ?: "Sin vendedor asignado"

            GOperatBoothRow(
                boothId = booth.id,
                boothName = booth.name,
                boothCode = booth.boothCode,
                sellerName = sellerName,
                isBoothActive = !booth.isSuspended,
                totalSales = bSales,
                ticketsCount = bTickets.size,
                operationalCommissionPct = operationalPct,
                generatedOperationalCommission = bOpComm,
                discountsAmount = bDiscountsAmt,
                discountsCount = bDiscounts.size,
                paperRollConsumedCm = bConsumedCm,
                paperRollConsumedRolls = bConsumedRolls,
                paperRollUnitCost = bUnitCost,
                paperRollConsumedCost = bConsumedCost,
                paperRollPrintEventsCount = bRollLogs.size,
                paperRollDistributedRolls = bDistRolls,
                paperRollDistributedCost = bDistCost,
                utileriaExpensesAmount = bUtileriaAmt,
                utileriaExpensesCount = bUtileria.size,
                totalOperationalExpenses = bTotalExpenses,
                expenseToSalesPct = bExpenseToSalesPct,
                commissionConsumedPct = bCommConsumedPct,
                operationalBalance = bBalance,
                isLoss = bIsLoss,
                remainingRollsInBooth = paperStatus.remainingRolls,
                isLowPaperAlert = paperStatus.isAtOrBelowMinimum,
                isPaperConfigured = paperStatus.isConfigured,
                paperStockLevel = paperStatus.level
            )
        }.sortedWith(
            compareByDescending<GOperatBoothRow> { it.isLoss }
                .thenBy { it.operationalBalance }
                .thenByDescending { it.totalOperationalExpenses }
                .thenBy { it.boothName.lowercase(Locale.US) }
        )

        // 6. Totals
        val totalSales = round2(boothRows.sumOf { it.totalSales })
        val totalTicketsCount = boothRows.sumOf { it.ticketsCount }
        val generatedOperationalCommission = round2(totalSales * operationalPct / 100.0)

        val totalDiscountsAmount = round2(filteredDiscounts.sumOf { it.amount })
        val sellerDiscountsAmount = round2(
            filteredDiscounts
                .filter { it.detailedByRoleEnum == UserRole.SELLER || it.detailedByRoleEnum == UserRole.ROTATOR }
                .sumOf { it.amount }
        )
        val adminDiscountsAmount = round2(
            filteredDiscounts
                .filter { it.detailedByRoleEnum == UserRole.ADMINISTRATOR || it.detailedByRoleEnum.isExecutive }
                .sumOf { it.amount }
        )

        val totalPaperRollConsumedCm = round2(boothRows.sumOf { it.paperRollConsumedCm })
        val totalPaperRollConsumedRolls = boothRows.sumOf { it.paperRollConsumedRolls }
        val totalPaperRollConsumedCost = round2(boothRows.sumOf { it.paperRollConsumedCost })
        val totalPaperRollPrintEventsCount = rollLogsInPeriod.size
        val totalPaperRollDistributedRolls = boothRows.sumOf { it.paperRollDistributedRolls }
        val totalPaperRollDistributedCost = round2(boothRows.sumOf { it.paperRollDistributedCost })

        val totalUtileriaExpensesAmount = round2(utileriaInPeriod.sumOf { it.amount })
        val totalOperationalExpenses = round2(
            totalDiscountsAmount + totalPaperRollConsumedCost + totalUtileriaExpensesAmount
        )

        val operationalBalance = round2(generatedOperationalCommission - totalOperationalExpenses)
        val isNegativeBalance = operationalBalance < -0.005
        val isPositiveBalance = operationalBalance > 0.005
        val expenseToSalesPct = if (totalSales > 0.0) (totalOperationalExpenses / totalSales) * 100.0 else 0.0
        val commissionConsumedPct = when {
            generatedOperationalCommission > 0.0 -> (totalOperationalExpenses / generatedOperationalCommission) * 100.0
            totalOperationalExpenses > 0.0 -> 100.0
            else -> 0.0
        }

        val discountCategoryRows = filteredDiscounts
            .groupBy { it.discountTypeEnum }
            .map { (type, list) ->
                val sum = round2(list.sumOf { it.amount })
                val share = if (totalDiscountsAmount > 0.0) (sum / totalDiscountsAmount) * 100.0 else 0.0
                GOperatDiscountCategorySummary(
                    discountType = type,
                    labelEs = type.labelEs,
                    totalAmount = sum,
                    count = list.size,
                    sharePct = share
                )
            }
            .sortedByDescending { it.totalAmount }

        return GOperatReport(
            adminId = admin.id,
            adminName = admin.fullName,
            isCommissionAdmin = admin.compEnum == CompensationType.PERCENTAGE,
            operationalCommissionPct = operationalPct,
            rangeStartDateKey = normalizedStart,
            rangeEndDateKey = normalizedEnd,
            rangeStartDisplay = formatDayKeyDisplay(normalizedStart),
            rangeEndDisplay = formatDayKeyDisplay(normalizedEnd),
            analysisDaysCount = analysisDaysCount,
            selectedBoothId = selectedBoothId,
            selectedBoothLabel = selectedBoothLabel,
            boothsIncludedCount = includedBooths.size,
            totalSales = totalSales,
            totalTicketsCount = totalTicketsCount,
            generatedOperationalCommission = generatedOperationalCommission,
            totalDiscountsAmount = totalDiscountsAmount,
            sellerDiscountsAmount = sellerDiscountsAmount,
            adminDiscountsAmount = adminDiscountsAmount,
            totalDiscountsCount = filteredDiscounts.size,
            totalPaperRollConsumedCm = totalPaperRollConsumedCm,
            totalPaperRollConsumedRolls = totalPaperRollConsumedRolls,
            totalPaperRollConsumedCost = totalPaperRollConsumedCost,
            totalPaperRollPrintEventsCount = totalPaperRollPrintEventsCount,
            totalPaperRollDistributedRolls = totalPaperRollDistributedRolls,
            totalPaperRollDistributedCost = totalPaperRollDistributedCost,
            totalUtileriaExpensesAmount = totalUtileriaExpensesAmount,
            totalUtileriaExpensesCount = utileriaInPeriod.size,
            totalOperationalExpenses = totalOperationalExpenses,
            operationalBalance = operationalBalance,
            isNegativeBalance = isNegativeBalance,
            isPositiveBalance = isPositiveBalance,
            expenseToSalesPct = expenseToSalesPct,
            commissionConsumedPct = commissionConsumedPct,
            lossBoothsCount = boothRows.count { it.isLoss },
            surplusBoothsCount = boothRows.count { !it.isLoss && (it.totalSales > 0.0 || it.totalOperationalExpenses > 0.0) },
            lowPaperBoothsCount = boothRows.count { it.isLowPaperAlert },
            totalRemainingRollsInBooths = boothRows.sumOf { it.remainingRollsInBooth },
            boothRows = boothRows,
            discountCategoryRows = discountCategoryRows,
            filteredDiscounts = filteredDiscounts,
            rollLogsInPeriod = rollLogsInPeriod,
            rollDistributionsInPeriod = rollDistributionsInPeriod,
            utileriaExpensesInPeriod = utileriaInPeriod
        )
    }

    fun formatDayKeyDisplay(dayKey: String): String {
        val parts = dayKey.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dayKey
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
