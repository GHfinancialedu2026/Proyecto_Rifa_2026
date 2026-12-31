package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Scope filter for the Seller Finanzas commission summary and draws list:
 * - [ALL]: Includes all draws sold by the Seller (active, pending collection, and collected).
 * - [COLLECTED_ONLY]: Includes strictly draws already collected (`collectionStatus == COLLECTED`).
 */
enum class SellerFinanzasCollectionScope(val labelEs: String) {
    ALL("Todos"),
    COLLECTED_ONLY("Sorteos Cobrados")
}

/**
 * Aggregated draw row for a single commission-based Seller on a given Date + Draw,
 * strictly scoped to valid sales made by that Seller's user account (`sellerId == seller.id`).
 */
data class SellerFinanzasDrawRow(
    val rowKey: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val payoutMultiplier: Double,
    val shiftDayKey: String,
    val shiftDateMillis: Long,
    val displayDate: String,
    val shortDisplayDate: String,
    val totalSales: Double,
    val winningNumber: String?,
    val rowPrize: Double,
    val playCount: Int,
    val isActiveShift: Boolean = false,
    val isCollected: Boolean = false,
    val fixedShiftEquivalent: Double = 0.0
)

/**
 * Financial summary for a Seller (`UserRole.SELLER`) under either [CompensationType.PERCENTAGE]
 * or [CompensationType.FIXED].
 * Computed strictly from draws sold by the Seller's own user account.
 * Intentionally OMITS any total prize sum per business specification.
 */
data class SellerFinanzasSummary(
    val totalDraws: Int,
    val totalPlays: Int,
    val totalSales: Double,
    val averageSalePerDraw: Double,
    val commissionPct: Double,
    val grossCommissionEarned: Double,
    val averageCommissionPerDraw: Double,
    val rotatorShiftDeductions: Double,
    val rotatorShiftDeductionsCount: Int,
    val activeLoanInstallmentDeduction: Double,
    val activeLoanRemainingBalance: Double,
    val activeLoanCount: Int,
    val estimatedNetCommissionPayable: Double,
    val latestPayrollReceipt: PayrollReceiptEntity?,
    val compensationType: CompensationType = CompensationType.PERCENTAGE,
    val fixedShiftGrossEarned: Double = 0.0,
    val fixedAverageShiftRate: Double = 0.0,
    val fixedBoothTotalEquivalent: Double = 0.0,
    val fixedRotatorShiftsDiscountCount: Int = 0,
    val fixedRotatorShiftsDiscountTotal: Double = 0.0,
    val fixedEstimatedNetPayable: Double = 0.0
) {
    val isFixedSalary: Boolean
        get() = compensationType == CompensationType.FIXED
}

data class RotatorExcludedDrawEntry(
    val dateKey: String,
    val displayDate: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val rotatorId: String,
    val rotatorName: String,
    val ticketCount: Int,
    val totalSales: Double,
    val shiftWageEquivalent: Double = 0.0
)

data class BoothRotatorFinanzasSummary(
    val totalRotatorSales: Double,
    val totalRotatorDrawsCount: Int,
    val totalRotatorTicketsCount: Int,
    val distinctDatesDisplay: List<String>,
    val entries: List<RotatorExcludedDrawEntry>,
    val totalRotatorShiftDiscount: Double = 0.0
) {
    val hasRotatorActivity: Boolean
        get() = entries.isNotEmpty()
}

object SellerFinanzasEngine {

    /**
     * Strict access rule:
     * The "Finanzas" menu option is available to users of role [UserRole.SELLER]
     * under either commission on sales ([CompensationType.PERCENTAGE]) or fixed salary
     * ([CompensationType.FIXED]).
     * Rotators (`UserRole.ROTATOR`), administrators, and all other roles are strictly excluded.
     */
    fun isFinanzasAvailableForUser(user: UserEntity?): Boolean {
        return user != null &&
            user.roleEnum == UserRole.SELLER &&
            (user.compEnum == CompensationType.PERCENTAGE || user.compEnum == CompensationType.FIXED)
    }

    /**
     * Resolves the ordered list of draws used to map a draw ID to shift slot 1 / 2 / 3.
     */
    fun resolveOrderedBoothDraws(
        booth: BoothEntity?,
        allTenantDraws: List<DrawEntity>
    ): List<DrawEntity> {
        val permittedIds = booth?.permittedDrawIds.orEmpty().toSet()
        val scoped = if (permittedIds.isNotEmpty()) {
            val matching = allTenantDraws.filter { it.id in permittedIds }
            if (matching.isNotEmpty()) matching else allTenantDraws
        } else {
            allTenantDraws
        }
        return RestrictedNumberValidator.sortDrawsByCutoffAscending(scoped)
    }

    /**
     * Resolves the exact fixed-salary wage equivalent for one shift ([drawId]) of [seller].
     * Uses `shift1Wage` / `shift2Wage` / `shift3Wage` by draw cutoff order, falling back to
     * `dailyWage / drawCount`, `(biweeklyFixedSalary / 15) / drawCount`, or `(monthlyFixedSalary / 30) / drawCount`.
     */
    fun resolveFixedShiftRate(
        seller: UserEntity?,
        drawId: String,
        orderedDraws: List<DrawEntity>
    ): Double {
        if (seller == null || seller.compEnum != CompensationType.FIXED) return 0.0
        val boothDrawCount = orderedDraws.size.coerceAtLeast(1)
        val drawOrderIndex = orderedDraws.indexOfFirst { it.id == drawId }.let { idx ->
            if (idx >= 0) idx else 0
        }
        val direct = RotatorAssignmentEngine.computeSellerShiftWageDeduction(
            seller = seller,
            drawOrderIndex = drawOrderIndex,
            boothDrawCount = boothDrawCount
        )
        if (direct > 0.0) return direct
        val configuredShiftWages = listOf(seller.shift1Wage, seller.shift2Wage, seller.shift3Wage).filter { it > 0.0 }
        if (configuredShiftWages.isNotEmpty()) {
            return configuredShiftWages.average()
        }
        if (seller.isBiweeklyFixedSalary && seller.biweeklyFixedSalary > 0.0) {
            return (seller.biweeklyFixedSalary / 15.0) / boothDrawCount
        }
        if (seller.monthlyFixedSalary > 0.0) {
            return (seller.monthlyFixedSalary / 30.0) / boothDrawCount
        }
        return 0.0
    }

    /**
     * Resolves a default representative per-shift wage for [seller] when no sold shifts exist in the filter window.
     */
    fun resolveDefaultFixedShiftRate(
        seller: UserEntity?,
        orderedDraws: List<DrawEntity>
    ): Double {
        if (seller == null || seller.compEnum != CompensationType.FIXED) return 0.0
        val boothDrawCount = orderedDraws.size.coerceAtLeast(1)
        if (orderedDraws.isNotEmpty()) {
            val rates = orderedDraws.map { resolveFixedShiftRate(seller, it.id, orderedDraws) }.filter { it > 0.0 }
            if (rates.isNotEmpty()) return rates.average()
        }
        val configured = listOf(seller.shift1Wage, seller.shift2Wage, seller.shift3Wage).filter { it > 0.0 }
        if (configured.isNotEmpty()) return configured.average()
        if (seller.dailyWage > 0.0) return seller.dailyWage / boothDrawCount
        if (seller.isBiweeklyFixedSalary && seller.biweeklyFixedSalary > 0.0) {
            return (seller.biweeklyFixedSalary / 15.0) / boothDrawCount
        }
        if (seller.monthlyFixedSalary > 0.0) {
            return (seller.monthlyFixedSalary / 30.0) / boothDrawCount
        }
        return 0.0
    }

    private fun displayDateOf(epochMillis: Long, timeZone: TimeZone): String {
        return SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }.format(Date(epochMillis))
    }

    private fun shortDisplayDateOf(epochMillis: Long, timeZone: TimeZone): String {
        return SimpleDateFormat("dd/MM/yy", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }.format(Date(epochMillis))
    }

    private fun startOfDayMillis(epochMillis: Long, timeZone: TimeZone): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun endOfDayMillis(epochMillis: Long, timeZone: TimeZone): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    private data class SellerShiftContribution(
        val drawId: String,
        val shiftDayKey: String,
        val boothId: String,
        val totalSold: Double,
        val playCount: Int,
        val winningNumber: String?,
        val equivalentPrize: Double,
        val shiftDateMillis: Long,
        val drawName: String,
        val drawColorHex: Long,
        val cutoffTime: String,
        val payoutMultiplier: Double,
        val isActiveShift: Boolean,
        val isCollected: Boolean
    )

    /**
     * Builds draw rows strictly for [seller] (`sellerId == seller.id`), reflecting ONLY
     * draws sold by that user's account (combining persisted finished snapshots and any
     * live/recent finalized tickets not yet persisted, with zero double counting).
     * Sales made by Rotators or other Sellers—even in the same booth—are strictly excluded.
     */
    fun buildSellerSalesRows(
        seller: UserEntity?,
        tenantId: String,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        booth: BoothEntity? = null
    ): List<SellerFinanzasDrawRow> {
        if (seller == null) return emptyList()

        val tenantDraws = draws.filter { it.tenantId == tenantId }
        val drawsById = tenantDraws.associateBy { it.id }
        val orderedDraws = resolveOrderedBoothDraws(booth, tenantDraws)
        val todayKey = FinishedDrawSnapshotBuilder.dayKeyOf(serverNowMillis, timeZone)

        val sellerPersisted = persistedFinishedRecords.filter { rec ->
            rec.tenantId == tenantId &&
                rec.sellerId == seller.id &&
                rec.totalSold > 0.0
        }

        val sellerFinalizedTickets = tickets.filter { t ->
            t.tenantId == tenantId &&
                t.sellerId == seller.id &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.amount > 0.0
        }

        // Index contributions by deterministic (drawId, shiftDayKey, boothId) so persisted snapshots win
        // while live/unpersisted shifts (including today's active draw) are seamlessly included without duplicates.
        val contributionsByKey = LinkedHashMap<Triple<String, String, String>, SellerShiftContribution>()

        sellerPersisted.forEach { rec ->
            val draw = drawsById[rec.drawId]
            val key = Triple(rec.drawId, rec.shiftDayKey, rec.boothId)
            contributionsByKey[key] = SellerShiftContribution(
                drawId = rec.drawId,
                shiftDayKey = rec.shiftDayKey,
                boothId = rec.boothId,
                totalSold = rec.totalSold,
                playCount = rec.playCount,
                winningNumber = rec.winningNumber?.trim()?.takeIf(String::isNotBlank)?.padStart(2, '0'),
                equivalentPrize = rec.equivalentPrize,
                shiftDateMillis = rec.shiftDateMillis,
                drawName = rec.drawName.ifBlank { draw?.name ?: "Sorteo" },
                drawColorHex = draw?.colorHex ?: rec.drawColorHex,
                cutoffTime = rec.cutoffTime.ifBlank { draw?.cutoffTime.orEmpty() },
                payoutMultiplier = rec.payoutMultiplier.coerceAtLeast(1.0),
                isActiveShift = false,
                isCollected = rec.collectionStatus == FinishedDrawSnapshotBuilder.STATUS_COLLECTED
            )
        }

        sellerFinalizedTickets
            .groupBy { t ->
                Triple(
                    t.drawId,
                    FinishedDrawSnapshotBuilder.dayKeyOf(t.createdAt, timeZone),
                    t.boothId
                )
            }
            .forEach { (key, shiftTickets) ->
                if (key in contributionsByKey) return@forEach
                val (drawId, shiftDayKey, boothId) = key
                val draw = drawsById[drawId]
                val safeMult = (draw?.payoutMultiplier ?: 80.0).coerceAtLeast(1.0)
                val resolvedWinner = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                    draw = draw,
                    targetDateKey = shiftDayKey,
                    dailyRegistry = dailyRegistry,
                    finishedRecords = persistedFinishedRecords.filter { it.tenantId == tenantId },
                    todayKey = todayKey
                )
                val prize = if (resolvedWinner != null) {
                    shiftTickets
                        .filter { it.number.trim().padStart(2, '0') == resolvedWinner }
                        .sumOf { it.amount * safeMult }
                } else {
                    0.0
                }
                val isFinished = draw == null || FinishedDrawSnapshotBuilder.isShiftFinished(
                    draw = draw,
                    shiftDayKey = shiftDayKey,
                    todayKey = todayKey,
                    serverNowMillis = serverNowMillis,
                    timeZone = timeZone
                )
                contributionsByKey[key] = SellerShiftContribution(
                    drawId = drawId,
                    shiftDayKey = shiftDayKey,
                    boothId = boothId,
                    totalSold = shiftTickets.sumOf { it.amount },
                    playCount = shiftTickets.size,
                    winningNumber = resolvedWinner,
                    equivalentPrize = prize,
                    shiftDateMillis = shiftTickets.maxOf { it.createdAt },
                    drawName = draw?.name ?: "Sorteo",
                    drawColorHex = draw?.colorHex ?: 0xFF0F766EL,
                    cutoffTime = draw?.cutoffTime.orEmpty(),
                    payoutMultiplier = safeMult,
                    isActiveShift = !isFinished,
                    isCollected = isFinished && shiftTickets.all { it.shiftStateEnum == ShiftAccountingState.SETTLED }
                )
            }

        val sellerTicketsByDrawAndDay = sellerFinalizedTickets.groupBy { t ->
            t.drawId to FinishedDrawSnapshotBuilder.dayKeyOf(t.createdAt, timeZone)
        }
        val tenantPersisted = persistedFinishedRecords.filter { it.tenantId == tenantId }

        return contributionsByKey.values
            .groupBy { it.drawId to it.shiftDayKey }
            .map { (key, group) ->
                val (drawId, shiftDayKey) = key
                val sample = group.maxBy { it.shiftDateMillis }
                val draw = drawsById[drawId]
                val safeMult = sample.payoutMultiplier.coerceAtLeast(1.0)

                val resolvedWinner = group
                    .firstNotNullOfOrNull { it.winningNumber }
                    ?: SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                        draw = draw,
                        targetDateKey = shiftDayKey,
                        dailyRegistry = dailyRegistry,
                        finishedRecords = tenantPersisted,
                        todayKey = todayKey
                    )

                val allMatchWinner = resolvedWinner != null &&
                    group.all { it.winningNumber == resolvedWinner }
                val matchingTickets = sellerTicketsByDrawAndDay[key].orEmpty()
                val rowPrize = when {
                    resolvedWinner == null -> 0.0
                    allMatchWinner -> group.sumOf { it.equivalentPrize }
                    matchingTickets.isNotEmpty() -> matchingTickets
                        .filter { it.number.trim().padStart(2, '0') == resolvedWinner }
                        .sumOf { it.amount * safeMult }
                    else -> group.sumOf { it.equivalentPrize }
                }

                SellerFinanzasDrawRow(
                    rowKey = "${drawId}_${shiftDayKey}",
                    drawId = drawId,
                    drawName = sample.drawName,
                    drawColorHex = sample.drawColorHex,
                    cutoffTime = sample.cutoffTime,
                    payoutMultiplier = safeMult,
                    shiftDayKey = shiftDayKey,
                    shiftDateMillis = sample.shiftDateMillis,
                    displayDate = displayDateOf(sample.shiftDateMillis, timeZone),
                    shortDisplayDate = shortDisplayDateOf(sample.shiftDateMillis, timeZone),
                    totalSales = group.sumOf { it.totalSold },
                    winningNumber = resolvedWinner,
                    rowPrize = rowPrize,
                    playCount = group.sumOf { it.playCount },
                    isActiveShift = group.any { it.isActiveShift },
                    isCollected = group.isNotEmpty() && group.all { it.isCollected },
                    fixedShiftEquivalent = if (seller.compEnum == CompensationType.FIXED) {
                        resolveFixedShiftRate(seller, drawId, orderedDraws)
                    } else {
                        0.0
                    }
                )
            }
            .sortedWith(
                compareByDescending<SellerFinanzasDrawRow> { it.shiftDayKey }
                    .thenByDescending { it.shiftDateMillis }
                    .thenBy { it.drawName }
            )
    }

    /**
     * Filters seller draw rows by inclusive date interval, optional shift/draw ID,
     * and collection scope ([SellerFinanzasCollectionScope.ALL] or [SellerFinanzasCollectionScope.COLLECTED_ONLY]).
     */
    fun filterSellerSalesRows(
        rows: List<SellerFinanzasDrawRow>,
        startDateMillis: Long?,
        endDateMillis: Long?,
        drawIdFilter: String,
        collectionScope: SellerFinanzasCollectionScope = SellerFinanzasCollectionScope.ALL,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<SellerFinanzasDrawRow> {
        val startBound = startDateMillis?.let { startOfDayMillis(it, timeZone) }
        val endBound = endDateMillis?.let { endOfDayMillis(it, timeZone) }
        return rows.filter { row ->
            val inStart = startBound == null || row.shiftDateMillis >= startBound
            val inEnd = endBound == null || row.shiftDateMillis <= endBound
            val matchesDraw = drawIdFilter.isBlank() || row.drawId == drawIdFilter
            val matchesCollection = when (collectionScope) {
                SellerFinanzasCollectionScope.ALL -> true
                SellerFinanzasCollectionScope.COLLECTED_ONLY -> row.isCollected
            }
            inStart && inEnd && matchesDraw && matchesCollection
        }
    }

    /**
     * Computes full financial summary for [seller] strictly over [filteredRows]
     * (draws sold by that user), supporting both [CompensationType.PERCENTAGE] and [CompensationType.FIXED]:
     * - Percentage sellers: commission on own sales minus shift/loan deductions.
     * - Fixed-salary sellers: shift-based payment equivalent for turns sold by the seller,
     *   full transparent total discount for turns sold by rotator(s) in the booth,
     *   and active internal loan installment deduction (if registered).
     * Strictly omits any prize totals.
     */
    fun computeCommissionSummary(
        seller: UserEntity,
        filteredRows: List<SellerFinanzasDrawRow>,
        startDateMillis: Long?,
        endDateMillis: Long?,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        timeZone: TimeZone = TimeZone.getDefault(),
        rotatorSummary: BoothRotatorFinanzasSummary? = null,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity> = emptyList(),
        orderedBoothDraws: List<DrawEntity> = emptyList(),
        drawIdFilter: String = ""
    ): SellerFinanzasSummary {
        val totalDraws = filteredRows.size
        val totalPlays = filteredRows.sumOf { it.playCount }
        val totalSales = filteredRows.sumOf { it.totalSales }
        val avgSalePerDraw = if (totalDraws > 0) totalSales / totalDraws else 0.0

        val commissionPct = seller.commissionPct.coerceAtLeast(0.0)
        val grossCommission = totalSales * (commissionPct / 100.0)
        val avgCommissionPerDraw = if (totalDraws > 0) grossCommission / totalDraws else 0.0

        val startBound = startDateMillis?.let { startOfDayMillis(it, timeZone) }
        val endBound = endDateMillis?.let { endOfDayMillis(it, timeZone) }

        val scopedAbsentShifts = substituteShifts.filter { shift ->
            shift.tenantId == seller.tenantId &&
                shift.absentSellerId == seller.id &&
                (startBound == null || shift.createdAt >= startBound) &&
                (endBound == null || shift.createdAt <= endBound)
        }
        val rotatorDeductions = scopedAbsentShifts.sumOf { it.shiftWageAmount }
        val grossAfterShiftDeductions = (grossCommission - rotatorDeductions).coerceAtLeast(0.0)

        val activeLoans = internalLoans.filter { loan ->
            loan.tenantId == seller.tenantId &&
                loan.employeeId == seller.id &&
                loan.statusEnum == ApprovalStatus.APPROVED &&
                loan.remainingBalance > 0.01
        }
        val loanInstallment = activeLoans.sumOf { loan -> loan.periodicDeductionAmount }
        val loanRemaining = activeLoans.sumOf { it.remainingBalance }

        val estimatedNet = (grossAfterShiftDeductions - loanInstallment).coerceAtLeast(0.0)
        val latestReceipt = payrollReceipts
            .filter { it.tenantId == seller.tenantId && it.employeeId == seller.id }
            .maxByOrNull { it.createdAt }

        // --- Fixed-salary seller calculations (shifts sold + rotator-sold shift discounts + loans) ---
        val isFixed = seller.compEnum == CompensationType.FIXED
        val fixedShiftGrossEarned = if (isFixed) {
            filteredRows.sumOf { row ->
                if (row.fixedShiftEquivalent > 0.0) {
                    row.fixedShiftEquivalent
                } else {
                    resolveFixedShiftRate(seller, row.drawId, orderedBoothDraws)
                }
            }
        } else {
            0.0
        }
        val fixedAverageShiftRate = if (isFixed) {
            if (totalDraws > 0) fixedShiftGrossEarned / totalDraws
            else resolveDefaultFixedShiftRate(seller, orderedBoothDraws)
        } else {
            0.0
        }

        // Deduplicated rotator-sold shift discounts for fixed-salary sellers
        var fixedRotatorDiscountCount = 0
        var fixedRotatorDiscountTotal = 0.0
        if (isFixed) {
            val drawOrderById = orderedBoothDraws.mapIndexed { idx, d -> d.id to (idx + 1) }.toMap()
            val accountedDrawSlots = mutableSetOf<String>() // "dateKey|drawId"
            val accountedShiftNumSlots = mutableSetOf<String>() // "dateKey|shiftNum1Based"

            val nonWorkedBySlot = nonWorkedShifts
                .filter { it.tenantId == seller.tenantId && it.sellerId == seller.id && !it.isCancelled }
                .associateBy { "${it.shiftDateKey}|${it.drawId}" }

            // 1) Shifts actually sold by rotator(s) in the booth (from live/historical tickets)
            rotatorSummary?.entries?.forEach { entry ->
                val slotKey = "${entry.dateKey}|${entry.drawId}"
                if (accountedDrawSlots.add(slotKey)) {
                    val shiftNum = drawOrderById[entry.drawId]
                    if (shiftNum != null) accountedShiftNumSlots.add("${entry.dateKey}|$shiftNum")
                    val matchedNonWorked = nonWorkedBySlot[slotKey]
                    val shiftDiscount = when {
                        entry.shiftWageEquivalent > 0.0 -> entry.shiftWageEquivalent
                        matchedNonWorked != null && matchedNonWorked.sellerShiftWageDeduction > 0.0 ->
                            matchedNonWorked.sellerShiftWageDeduction
                        else -> resolveFixedShiftRate(seller, entry.drawId, orderedBoothDraws)
                    }
                    fixedRotatorDiscountCount++
                    fixedRotatorDiscountTotal += shiftDiscount
                }
            }

            // 2) Any persisted SellerNonWorkedShiftEntity with rotator sales not already matched by tickets
            nonWorkedShifts
                .filter { shift ->
                    shift.tenantId == seller.tenantId &&
                        shift.sellerId == seller.id &&
                        !shift.isCancelled &&
                        (shift.rotatorSoldInDraw || shift.rotatorSalesTotal > 0.0) &&
                        (startBound == null || shift.shiftDateMillis >= startBound) &&
                        (endBound == null || shift.shiftDateMillis <= endBound) &&
                        (drawIdFilter.isBlank() || shift.drawId == drawIdFilter)
                }
                .forEach { shift ->
                    val slotKey = "${shift.shiftDateKey}|${shift.drawId}"
                    if (accountedDrawSlots.add(slotKey)) {
                        val shiftNum = drawOrderById[shift.drawId]
                        if (shiftNum != null) accountedShiftNumSlots.add("${shift.shiftDateKey}|$shiftNum")
                        val shiftDiscount = if (shift.sellerShiftWageDeduction > 0.0) {
                            shift.sellerShiftWageDeduction
                        } else {
                            resolveFixedShiftRate(seller, shift.drawId, orderedBoothDraws)
                        }
                        fixedRotatorDiscountCount++
                        fixedRotatorDiscountTotal += shiftDiscount
                    }
                }

            // 3) Any manual HR SubstituteShiftEntity records not already covered by (1) or (2)
            if (drawIdFilter.isBlank()) {
                scopedAbsentShifts.forEach { manualShift ->
                    val dKey = FinishedDrawSnapshotBuilder.dayKeyOf(manualShift.createdAt, timeZone)
                    val parsedShiftSlot = when {
                        manualShift.shiftName.contains("1") -> 1
                        manualShift.shiftName.contains("2") -> 2
                        manualShift.shiftName.contains("3") -> 3
                        else -> null
                    }
                    val shiftSlotKey = if (parsedShiftSlot != null) {
                        "$dKey|$parsedShiftSlot"
                    } else {
                        "$dKey|manual_${manualShift.id}"
                    }
                    if (shiftSlotKey !in accountedShiftNumSlots) {
                        accountedShiftNumSlots.add(shiftSlotKey)
                        val amount = if (manualShift.shiftWageAmount > 0.0) {
                            manualShift.shiftWageAmount
                        } else {
                            RotatorAssignmentEngine.computeSellerShiftWageDeduction(
                                seller = seller,
                                drawOrderIndex = ((parsedShiftSlot ?: 1) - 1).coerceAtLeast(0),
                                boothDrawCount = orderedBoothDraws.size.coerceAtLeast(1)
                            )
                        }
                        fixedRotatorDiscountCount++
                        fixedRotatorDiscountTotal += amount
                    }
                }
            }
        }

        val fixedBoothTotalEquivalent = fixedShiftGrossEarned + fixedRotatorDiscountTotal
        val fixedEstimatedNetPayable = (fixedShiftGrossEarned - loanInstallment).coerceAtLeast(0.0)

        return SellerFinanzasSummary(
            totalDraws = totalDraws,
            totalPlays = totalPlays,
            totalSales = totalSales,
            averageSalePerDraw = avgSalePerDraw,
            commissionPct = commissionPct,
            grossCommissionEarned = grossCommission,
            averageCommissionPerDraw = avgCommissionPerDraw,
            rotatorShiftDeductions = if (isFixed) fixedRotatorDiscountTotal else rotatorDeductions,
            rotatorShiftDeductionsCount = if (isFixed) fixedRotatorDiscountCount else scopedAbsentShifts.size,
            activeLoanInstallmentDeduction = loanInstallment,
            activeLoanRemainingBalance = loanRemaining,
            activeLoanCount = activeLoans.size,
            estimatedNetCommissionPayable = if (isFixed) fixedEstimatedNetPayable else estimatedNet,
            latestPayrollReceipt = latestReceipt,
            compensationType = seller.compEnum,
            fixedShiftGrossEarned = fixedShiftGrossEarned,
            fixedAverageShiftRate = fixedAverageShiftRate,
            fixedBoothTotalEquivalent = fixedBoothTotalEquivalent,
            fixedRotatorShiftsDiscountCount = fixedRotatorDiscountCount,
            fixedRotatorShiftsDiscountTotal = fixedRotatorDiscountTotal,
            fixedEstimatedNetPayable = fixedEstimatedNetPayable
        )
    }

    /**
     * Computes the summary of sales, draw count, dates, and (for fixed-salary sellers)
     * per-shift wage discounts executed by Rotator users in [booth] within the active Finanzas filter window.
     */
    fun buildBoothRotatorExcludedSummary(
        seller: UserEntity,
        booth: BoothEntity?,
        tickets: List<TicketSaleEntity>,
        draws: List<DrawEntity>,
        users: List<UserEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        startDateMillis: Long?,
        endDateMillis: Long?,
        drawIdFilter: String,
        timeZone: TimeZone = TimeZone.getDefault(),
        nonWorkedShifts: List<SellerNonWorkedShiftEntity> = emptyList()
    ): BoothRotatorFinanzasSummary {
        if (booth == null) {
            return BoothRotatorFinanzasSummary(
                totalRotatorSales = 0.0,
                totalRotatorDrawsCount = 0,
                totalRotatorTicketsCount = 0,
                distinctDatesDisplay = emptyList(),
                entries = emptyList(),
                totalRotatorShiftDiscount = 0.0
            )
        }
        val rotatorIds = RotatorMovementReportEngine.resolveKnownRotatorIds(booth, users, assignments)
        val usersById = users.associateBy { it.id }
        val tenantDraws = draws.filter { it.tenantId == seller.tenantId }
        val drawsById = draws.associateBy { it.id }
        val orderedDraws = resolveOrderedBoothDraws(booth, tenantDraws.ifEmpty { draws })
        val nonWorkedBySlot = nonWorkedShifts
            .filter { it.tenantId == seller.tenantId && it.sellerId == seller.id && !it.isCancelled }
            .associateBy { "${it.shiftDateKey}|${it.drawId}" }
        val startBound = startDateMillis?.let { startOfDayMillis(it, timeZone) }
        val endBound = endDateMillis?.let { endOfDayMillis(it, timeZone) }

        val rotatorTickets = tickets.filter { t ->
            t.boothId == booth.id &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.sellerId != seller.id &&
                t.sellerId in rotatorIds &&
                (startBound == null || t.createdAt >= startBound) &&
                (endBound == null || t.createdAt <= endBound) &&
                (drawIdFilter.isBlank() || t.drawId == drawIdFilter)
        }

        if (rotatorTickets.isEmpty()) {
            return BoothRotatorFinanzasSummary(
                totalRotatorSales = 0.0,
                totalRotatorDrawsCount = 0,
                totalRotatorTicketsCount = 0,
                distinctDatesDisplay = emptyList(),
                entries = emptyList(),
                totalRotatorShiftDiscount = 0.0
            )
        }

        data class GroupKey(val dateKey: String, val drawId: String, val rotatorId: String)

        val entries = rotatorTickets
            .groupBy { t ->
                GroupKey(
                    dateKey = RotatorMovementReportEngine.dayKeyOf(t.createdAt, timeZone),
                    drawId = t.drawId,
                    rotatorId = t.sellerId
                )
            }
            .map { (key, rows) ->
                val draw = drawsById[key.drawId]
                val rotName = usersById[key.rotatorId]?.fullName
                    ?: assignments.firstOrNull { it.rotatorId == key.rotatorId }?.rotatorName
                    ?: "Rotador"
                val slotKey = "${key.dateKey}|${key.drawId}"
                val shiftWage = if (seller.compEnum == CompensationType.FIXED) {
                    val persisted = nonWorkedBySlot[slotKey]?.sellerShiftWageDeduction ?: 0.0
                    if (persisted > 0.0) persisted else resolveFixedShiftRate(seller, key.drawId, orderedDraws)
                } else {
                    0.0
                }
                RotatorExcludedDrawEntry(
                    dateKey = key.dateKey,
                    displayDate = RotatorMovementReportEngine.displayDateKey(key.dateKey),
                    drawId = key.drawId,
                    drawName = draw?.name ?: "Sorteo",
                    drawColorHex = draw?.colorHex ?: 0xFF1565C0,
                    rotatorId = key.rotatorId,
                    rotatorName = rotName,
                    ticketCount = rows.map { it.ticketFolioUuid }.distinct().size,
                    totalSales = rows.sumOf { it.amount },
                    shiftWageEquivalent = shiftWage
                )
            }
            .sortedWith(
                compareByDescending<RotatorExcludedDrawEntry> { it.dateKey }
                    .thenBy { it.drawName.lowercase(Locale.US) }
            )

        val distinctDatesDisplay = entries
            .map { it.dateKey to it.displayDate }
            .distinctBy { it.first }
            .sortedByDescending { it.first }
            .map { it.second }

        val distinctDrawsBySlot = entries.distinctBy { "${it.dateKey}|${it.drawId}" }
        val distinctDrawsCount = distinctDrawsBySlot.size
        val totalShiftDiscount = distinctDrawsBySlot.sumOf { it.shiftWageEquivalent }

        return BoothRotatorFinanzasSummary(
            totalRotatorSales = entries.sumOf { it.totalSales },
            totalRotatorDrawsCount = distinctDrawsCount,
            totalRotatorTicketsCount = rotatorTickets.map { it.ticketFolioUuid }.distinct().size,
            distinctDatesDisplay = distinctDatesDisplay,
            entries = entries,
            totalRotatorShiftDiscount = totalShiftDiscount
        )
    }
}
