package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CajaDrawStatusFilter(val labelEs: String) {
    ALL("Todos"),
    PENDING("Pendiente por cobrar"),
    COLLECTED("Cobrado")
}

enum class CajaDrawCollectionStatus(
    val labelEs: String,
    val shortLabelEs: String
) {
    COLLECTED("Cobrado", "Cobrado"),
    PENDING("Pendiente por cobrar", "Pendiente")
}

/**
 * Aggregated finished draw row for a specific Booth on a given Date + Draw,
 * consolidating ALL valid sales and prizes from both Sellers and Rotators who operated that booth.
 */
data class BoothCajaDrawRow(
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
    val winningNumber: String?,
    val totalSales: Double,
    val totalPrize: Double,
    val collectionStatus: CajaDrawCollectionStatus,
    val playCount: Int,
    val winningPlayCount: Int,
    val operatorSummaries: List<String> = emptyList(),
    /** Sales made strictly by the titular/non-rotator Seller in this draw (commission base for % Sellers). */
    val sellerOwnSales: Double = totalSales,
    /** Sales made by Rotators in this draw. */
    val rotatorSales: Double = 0.0,
    /** Winning prizes physically paid by Rotators for tickets belonging to this booth draw/date. */
    val rotatorPrizesPaid: Double = 0.0,
    /** Net cash movement handled by Rotator(s) (`rotatorSales - rotatorPrizesPaid`), deducted from Seller Caja & Invoice. */
    val rotatorNetMovement: Double = 0.0,
    /** Names of Rotators who had sales or paid prizes in this draw. */
    val rotatorNames: List<String> = emptyList(),
    /** True when at least part of the Rotator's movement in this draw has already been collected by the Admin. */
    val rotatorCollectedByAdmin: Boolean = false,
    /** Folio(s) of Admin Cobro Rotador receipts covering this draw (if already collected). */
    val rotatorCollectionFolios: List<String> = emptyList(),
    /** Winning prizes on tickets sold strictly by the Seller in this draw. */
    val sellerOwnPrize: Double = totalPrize,
    /** Total winning prizes on tickets sold by Rotator(s) in this draw. */
    val rotatorTotalPrize: Double = 0.0,
    /** Winning prizes sold by Rotator(s) in this draw that were NOT paid by the Rotator (assumed by the Seller, whether still pending payout or already paid by the Seller). */
    val rotatorPrizesAssumedBySeller: Double = 0.0,
    /** Subset of rotator-sold winning prizes still pending payout (Pendiente de Pago). */
    val rotatorPendingPayoutPrizes: Double = 0.0,
    /** Total winning prizes physically marked PAID (Pagado) in this draw/date group. */
    val paidPrize: Double = 0.0
) {
    val hasRotatorActivity: Boolean
        get() = abs(rotatorSales) > 0.005 || abs(rotatorPrizesPaid) > 0.005 || abs(rotatorNetMovement) > 0.005 || rotatorTotalPrize > 0.005

    /** Seller's net cash in hand for this draw after deducting the Rotator's separate cash movement. */
    val cajaEnMano: Double get() = totalSales - totalPrize - rotatorNetMovement
}

data class SellerCajaSummary(
    val totalDraws: Int,
    val totalSales: Double,
    val totalPrizes: Double,
    val cajaEnMano: Double,
    val collectedCount: Int,
    val pendingCount: Int,
    val sellerOwnSales: Double = totalSales,
    val rotatorSales: Double = 0.0,
    val rotatorPrizesPaid: Double = 0.0,
    val rotatorNetMovement: Double = 0.0
) {
    val hasRotatorMovement: Boolean
        get() = abs(rotatorSales) > 0.005 || abs(rotatorPrizesPaid) > 0.005 || abs(rotatorNetMovement) > 0.005
}

/**
 * Seller Caja Accounting Overview ("Resumen Contable"):
 * - Total cash in hand to withdraw (`uncollectedTotalSales - uncollectedTotalPrizes - uncollectedSalesCommission [- rotatorNetMovement]`)
 * - Total prizes from uncollected draws
 * - Total paid prizes from uncollected draws
 * - Total money of unpaid winning tickets from already-collected draws
 * - Total sales commission from uncollected draws
 */
data class SellerCajaAccountingOverview(
    val uncollectedDrawsCount: Int,
    val uncollectedTotalSales: Double,
    val uncollectedSellerOwnSales: Double,
    val uncollectedTotalPrizes: Double,
    val uncollectedPaidPrizes: Double,
    val uncollectedSalesCommission: Double,
    val uncollectedRotatorNetMovement: Double,
    val cashInHandToWithdraw: Double,
    val unpaidTicketsInCollectedDrawsCount: Int,
    val unpaidTicketsInCollectedDrawsAmount: Double,
    val sellerCompensationType: CompensationType,
    val sellerCommissionPct: Double
) {
    val isNegative: Boolean get() = cashInHandToWithdraw < -0.005
    val isPositive: Boolean get() = cashInHandToWithdraw > 0.005
    val hasRotatorAdjustment: Boolean get() = abs(uncollectedRotatorNetMovement) > 0.005
}

/**
 * Settlement breakdown for COLLECTED ("Cobrado") draws shown in the top summary panel of Seller Caja.
 * Aggregates persisted figures from paid [CollectionInvoiceEntity] records linked to the queried
 * collected draws, with a clean fallback for any legacy collected draw lacking an invoice.
 */
data class CollectedDrawsSettlementSummary(
    val salesMinusPrizesBalance: Double,
    val deliveredToAdminAmount: Double,
    val leftByAdminToSellerAmount: Double,
    val sellerPayGeneratedAmount: Double,
    val totalSellerDiscountAmount: Double,
    val matchedInvoiceCount: Int
) {
    val netAdminTransfer: Double get() = deliveredToAdminAmount - leftByAdminToSellerAmount
}

/**
 * Winning ticket still in PENDING_PAYOUT ("Pendiente de Pago") belonging to a draw
 * that has already been marked COLLECTED ("Cobrado") by the Administrator for this booth.
 * Strictly omits sold-number unique IDs to uphold anti-fraud rules.
 */
data class PendingPayoutInCollectedDrawTicket(
    val folioUuid: String,
    val shortFolio: String,
    val qrCodeHash: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val winningNumber: String,
    val sellerName: String,
    val sellerRoleLabel: String,
    val customerCode: String,
    val winningBetAmount: Double,
    val prizeAmount: Double,
    val createdAt: Long,
    val isPrizeReclaimedByAdmin: Boolean = false,
    val prizeReclaimedStatus: String = "",
    val prizeReclaimedByAdminName: String = "",
    val prizeReclaimedInvoiceFolio: String = "",
    val prizeReclaimedAt: Long? = null
)

object SellerCajaEngine {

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

    private fun matchesBooth(
        boothId: String,
        boothCode: String,
        targetBooth: BoothEntity
    ): Boolean {
        if (boothId == targetBooth.id) return true
        val targetCode = targetBooth.boothCode.trim()
        return targetCode.isNotBlank() && boothCode.trim().equals(targetCode, ignoreCase = true)
    }

    /**
     * Builds booth-wide finished draw rows strictly for [booth], aggregating ALL draws sold
     * at that booth regardless of whether they were performed by a Seller or a Rotator.
     */
    fun buildBoothDrawRows(
        booth: BoothEntity?,
        tenantId: String,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        users: List<UserEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        rotatorCashCollections: List<RotatorCashCollectionEntity> = emptyList(),
        winningNumberSales: List<WinningNumberSaleEntity> = emptyList()
    ): List<BoothCajaDrawRow> {
        if (booth == null) return emptyList()

        val boothsById = booths.associateBy { it.id }
        val usersById = users.associateBy { it.id }
        val drawsById = draws.filter { it.tenantId == tenantId }.associateBy { it.id }
        val todayKey = FinishedDrawSnapshotBuilder.dayKeyOf(serverNowMillis, timeZone)
        val knownRotatorIds = users.filter { it.roleEnum == UserRole.ROTATOR }.map { it.id }.toSet()
        val boothRotatorCollections = rotatorCashCollections.filter { col ->
            col.tenantId == tenantId &&
                (col.boothIdsCsv.split(",").any { it.trim() == booth.id } ||
                    col.includedDrawKeySet.any { it.first == booth.id })
        }

        val boothPersisted = persistedFinishedRecords.filter { rec ->
            rec.tenantId == tenantId &&
                rec.totalSold > 0.0 &&
                matchesBooth(
                    boothId = rec.boothId,
                    boothCode = boothsById[rec.boothId]?.boothCode.orEmpty(),
                    targetBooth = booth
                )
        }

        val boothFinalizedTickets = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.amount > 0.0 &&
                matchesBooth(t.boothId, t.boothCode, booth)
        }

        val liveSnapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = tenantId,
            draws = draws,
            booths = booths,
            users = users,
            tickets = boothFinalizedTickets,
            existingSnapshots = boothPersisted,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        ).filter { rec ->
            rec.totalSold > 0.0 &&
                matchesBooth(
                    boothId = rec.boothId,
                    boothCode = boothsById[rec.boothId]?.boothCode.orEmpty(),
                    targetBooth = booth
                )
        }

        // Merge persisted + live snapshots per deterministic seller-shift id (persisted wins)
        val mergedBySellerShift = LinkedHashMap<String, FinishedDrawRecordEntity>()
        boothPersisted.forEach { mergedBySellerShift[it.id] = it }
        liveSnapshots.forEach { snap ->
            if (snap.id !in mergedBySellerShift) {
                mergedBySellerShift[snap.id] = snap
            }
        }

        val boothTicketsByDrawAndDay = boothFinalizedTickets.groupBy { t ->
            t.drawId to FinishedDrawSnapshotBuilder.dayKeyOf(t.createdAt, timeZone)
        }

        // Group strictly by (drawId, shiftDayKey, isCollected) so Seller + Rotator shifts in the SAME booth
        // and SAME pending/collected state combine into one authoritative draw record for that booth,
        // without ever mixing an already-COLLECTED record into a PENDING draw billed on an invoice.
        val groupedByDrawDayState = mergedBySellerShift.values
            .groupBy { Triple(it.drawId, it.shiftDayKey, it.isCollected) }
        val statesPerDrawDay = groupedByDrawDayState.keys
            .groupBy { it.first to it.second }
            .mapValues { it.value.size }

        return groupedByDrawDayState
            .map { (triple, group) ->
                val (drawId, shiftDayKey, isCollectedGroup) = triple
                val key = drawId to shiftDayKey
                val sample = group.maxBy { it.shiftDateMillis }
                val draw = drawsById[drawId]
                val safeMult = (group.firstOrNull()?.payoutMultiplier ?: draw?.payoutMultiplier ?: 80.0).coerceAtLeast(1.0)

                val resolvedWinner = group
                    .firstOrNull { !it.winningNumber.isNullOrBlank() }
                    ?.winningNumber
                    ?.trim()
                    ?.padStart(2, '0')
                    ?: SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                        draw = draw,
                        targetDateKey = shiftDayKey,
                        dailyRegistry = dailyRegistry,
                        finishedRecords = boothPersisted,
                        todayKey = todayKey
                    )

                val totalSales = group.sumOf { it.totalSold }
                val totalPlayCount = group.sumOf { it.playCount }

                val groupSellerIds = group.map { it.sellerId }.toSet()
                val matchingShiftTickets = boothTicketsByDrawAndDay[key].orEmpty()
                    .filter { it.sellerId in groupSellerIds }
                val allSnapshotsMatchWinner = resolvedWinner != null &&
                    group.all { it.winningNumber?.trim()?.padStart(2, '0') == resolvedWinner }

                val totalPrize: Double
                val winningPlayCount: Int
                if (resolvedWinner == null) {
                    totalPrize = 0.0
                    winningPlayCount = 0
                } else if (allSnapshotsMatchWinner) {
                    totalPrize = group.sumOf { it.equivalentPrize }
                    winningPlayCount = group.sumOf { it.winningPlayCount }
                } else if (matchingShiftTickets.isNotEmpty()) {
                    val winLines = matchingShiftTickets.filter { it.number.trim().padStart(2, '0') == resolvedWinner }
                    totalPrize = winLines.sumOf { it.amount * safeMult }
                    winningPlayCount = winLines.size
                } else {
                    totalPrize = group.sumOf { it.equivalentPrize }
                    winningPlayCount = group.sumOf { it.winningPlayCount }
                }

                val operators = group
                    .distinctBy { it.sellerId }
                    .map { rec ->
                        val roleTag = if (rec.sellerRoleEnum == UserRole.ROTATOR) "Rotador" else "Vendedor"
                        "${rec.sellerName.ifBlank { roleTag }} ($roleTag)"
                    }

                val rotatorRecordsInGroup = group.filter { rec ->
                    rec.sellerRoleEnum == UserRole.ROTATOR ||
                        rec.sellerId in knownRotatorIds ||
                        usersById[rec.sellerId]?.roleEnum == UserRole.ROTATOR
                }
                val rotatorSalesInDraw = roundMoney(rotatorRecordsInGroup.sumOf { it.totalSold })
                val sellerOwnSalesInDraw = roundMoney((totalSales - rotatorSalesInDraw).coerceAtLeast(0.0))
                val drawRotatorIds = (knownRotatorIds + rotatorRecordsInGroup.map { it.sellerId }).toSet()

                // Winning prizes physically paid by Rotator(s) for tickets belonging to this booth draw/date
                val rotatorPaidTicketRows = matchingShiftTickets.filter { t ->
                    (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                        t.prizePaidByUserId.isNotBlank() &&
                        t.prizePaidByUserId in drawRotatorIds
                }
                val coveredPaidFolios = rotatorPaidTicketRows.map { it.ticketFolioUuid }.toSet()
                val extraWinSalesPaidByRotator = winningNumberSales.filter { w ->
                    w.tenantId == tenantId &&
                        w.drawId == drawId &&
                        w.drawDateKey == shiftDayKey &&
                        matchesBooth(w.boothId, w.boothCode, booth) &&
                        w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                        w.paidByUserId.isNotBlank() &&
                        w.paidByUserId in drawRotatorIds &&
                        w.ticketFolioUuid !in coveredPaidFolios
                }
                val rotatorPrizesPaidInDraw = roundMoney(
                    rotatorPaidTicketRows.sumOf { line ->
                        when {
                            line.prizePaidAmount > 0.0 -> line.prizePaidAmount
                            line.prizeAmount > 0.0 -> line.prizeAmount
                            else -> line.amount * safeMult
                        }
                    } + extraWinSalesPaidByRotator.sumOf { it.prizeAmount }
                )
                val rotatorNetMovementInDraw = roundMoney(rotatorSalesInDraw - rotatorPrizesPaidInDraw)

                // Winning prizes generated specifically on tickets SOLD by Rotator(s) in this draw/date/state group
                val rotatorShiftTickets = matchingShiftTickets.filter { it.sellerId in drawRotatorIds }
                val rotatorTotalPrizeInDraw: Double = if (resolvedWinner == null) {
                    0.0
                } else if (rotatorRecordsInGroup.isNotEmpty() &&
                    rotatorRecordsInGroup.all { it.winningNumber?.trim()?.padStart(2, '0') == resolvedWinner }
                ) {
                    roundMoney(rotatorRecordsInGroup.sumOf { it.equivalentPrize })
                } else if (rotatorShiftTickets.isNotEmpty()) {
                    val rotWinLines = rotatorShiftTickets.filter { it.number.trim().padStart(2, '0') == resolvedWinner }
                    roundMoney(
                        rotWinLines.sumOf { line ->
                            if (line.prizeAmount > 0.0) line.prizeAmount else line.amount * safeMult
                        }
                    )
                } else {
                    roundMoney(rotatorRecordsInGroup.sumOf { it.equivalentPrize })
                }

                // Subset of Rotator-sold winning prizes that the Rotator physically paid themselves
                val rotatorPaidOwnTicketRows = rotatorPaidTicketRows.filter { it.sellerId in drawRotatorIds }
                val coveredRotOwnPaidFolios = rotatorPaidOwnTicketRows.map { it.ticketFolioUuid }.toSet()
                val extraRotOwnWinSalesPaidByRotator = extraWinSalesPaidByRotator.filter { w ->
                    w.sellerId in drawRotatorIds && w.ticketFolioUuid !in coveredRotOwnPaidFolios
                }
                val rotatorPrizesPaidOnOwnSalesInDraw = roundMoney(
                    rotatorPaidOwnTicketRows.sumOf { line ->
                        when {
                            line.prizePaidAmount > 0.0 -> line.prizePaidAmount
                            line.prizeAmount > 0.0 -> line.prizeAmount
                            else -> line.amount * safeMult
                        }
                    } + extraRotOwnWinSalesPaidByRotator.sumOf { it.prizeAmount }
                )

                // Prizes won on tickets sold by Rotator in this draw that were NOT paid by the Rotator:
                // the titular Seller MUST assume paying them (whether still pending payout or already paid by Seller)
                val rotatorPrizesAssumedBySellerInDraw = roundMoney(
                    (rotatorTotalPrizeInDraw - rotatorPrizesPaidOnOwnSalesInDraw).coerceAtLeast(0.0)
                )

                val rotatorPendingPayoutPrizesInDraw: Double = if (resolvedWinner == null) {
                    0.0
                } else if (rotatorShiftTickets.isNotEmpty()) {
                    val rotUnpaidWinLines = rotatorShiftTickets.filter { line ->
                        line.number.trim().padStart(2, '0') == resolvedWinner &&
                            !line.isPrizePaid &&
                            line.prizePayoutStatusEnum != PrizePayoutStatus.PAID
                    }
                    roundMoney(
                        rotUnpaidWinLines.sumOf { line ->
                            if (line.prizeAmount > 0.0) line.prizeAmount else line.amount * safeMult
                        }
                    )
                } else {
                    rotatorPrizesAssumedBySellerInDraw
                }
                val sellerOwnPrizeInDraw = roundMoney((totalPrize - rotatorTotalPrizeInDraw).coerceAtLeast(0.0))

                val rotatorNamesInDraw = buildList {
                    rotatorRecordsInGroup.forEach { rec ->
                        val n = rec.sellerName.ifBlank { usersById[rec.sellerId]?.fullName ?: "Rotador" }
                        if (n.isNotBlank()) add(n)
                    }
                    rotatorPaidTicketRows.forEach { t ->
                        val n = t.prizePaidByName.ifBlank { usersById[t.prizePaidByUserId]?.fullName ?: "Rotador" }
                        if (n.isNotBlank()) add(n)
                    }
                    extraWinSalesPaidByRotator.forEach { w ->
                        val n = w.paidByName.ifBlank { usersById[w.paidByUserId]?.fullName ?: "Rotador" }
                        if (n.isNotBlank()) add(n)
                    }
                }.distinct()

                val matchingCollectionsForDraw = boothRotatorCollections.filter { col ->
                    col.isPaid && Triple(booth.id, drawId, shiftDayKey) in col.includedDrawKeySet
                }
                val collectionFolios = matchingCollectionsForDraw.map { it.collectionFolio }.distinct()

                // Total winning prizes physically marked PAID (Pagado) in this draw/date group
                val allPaidTicketRowsInDraw = matchingShiftTickets.filter { t ->
                    (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                        (resolvedWinner == null || t.number.trim().padStart(2, '0') == resolvedWinner)
                }
                val allCoveredPaidFolios = allPaidTicketRowsInDraw.map { it.ticketFolioUuid }.toSet()
                val extraAllPaidWinSales = winningNumberSales.filter { w ->
                    w.tenantId == tenantId &&
                        w.drawId == drawId &&
                        w.drawDateKey == shiftDayKey &&
                        matchesBooth(w.boothId, w.boothCode, booth) &&
                        w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                        w.ticketFolioUuid !in allCoveredPaidFolios
                }
                val totalPaidPrizeInDraw = roundMoney(
                    allPaidTicketRowsInDraw.sumOf { line ->
                        when {
                            line.prizePaidAmount > 0.0 -> line.prizePaidAmount
                            line.prizeAmount > 0.0 -> line.prizeAmount
                            else -> line.amount * safeMult
                        }
                    } + extraAllPaidWinSales.sumOf { it.prizeAmount }
                )

                val hasMixedStates = (statesPerDrawDay[key] ?: 1) > 1
                val resolvedRowKey = if (hasMixedStates) {
                    "${drawId}_${shiftDayKey}_${if (isCollectedGroup) "collected" else "pending"}"
                } else {
                    "${drawId}_${shiftDayKey}"
                }

                BoothCajaDrawRow(
                    rowKey = resolvedRowKey,
                    drawId = drawId,
                    drawName = sample.drawName.ifBlank { draw?.name ?: "Sorteo" },
                    drawColorHex = draw?.colorHex ?: sample.drawColorHex,
                    cutoffTime = sample.cutoffTime.ifBlank { draw?.cutoffTime.orEmpty() },
                    payoutMultiplier = safeMult,
                    shiftDayKey = shiftDayKey,
                    shiftDateMillis = sample.shiftDateMillis,
                    displayDate = displayDateOf(sample.shiftDateMillis, timeZone),
                    shortDisplayDate = shortDisplayDateOf(sample.shiftDateMillis, timeZone),
                    winningNumber = resolvedWinner,
                    totalSales = totalSales,
                    totalPrize = totalPrize,
                    collectionStatus = if (isCollectedGroup) {
                        CajaDrawCollectionStatus.COLLECTED
                    } else {
                        CajaDrawCollectionStatus.PENDING
                    },
                    playCount = totalPlayCount,
                    winningPlayCount = winningPlayCount,
                    operatorSummaries = operators,
                    sellerOwnSales = sellerOwnSalesInDraw,
                    rotatorSales = rotatorSalesInDraw,
                    rotatorPrizesPaid = rotatorPrizesPaidInDraw,
                    rotatorNetMovement = rotatorNetMovementInDraw,
                    rotatorNames = rotatorNamesInDraw,
                    rotatorCollectedByAdmin = collectionFolios.isNotEmpty(),
                    rotatorCollectionFolios = collectionFolios,
                    sellerOwnPrize = sellerOwnPrizeInDraw,
                    rotatorTotalPrize = rotatorTotalPrizeInDraw,
                    rotatorPrizesAssumedBySeller = rotatorPrizesAssumedBySellerInDraw,
                    rotatorPendingPayoutPrizes = rotatorPendingPayoutPrizesInDraw,
                    paidPrize = totalPaidPrizeInDraw
                )
            }
            .sortedWith(
                compareByDescending<BoothCajaDrawRow> { it.shiftDayKey }
                    .thenByDescending { it.shiftDateMillis }
                    .thenBy { it.drawName }
            )
    }

    /**
     * Filters booth draw rows by inclusive date interval ([startDateMillis]..[endDateMillis])
     * and draw collection status ([statusFilter]).
     */
    fun filterBoothDrawRows(
        rows: List<BoothCajaDrawRow>,
        startDateMillis: Long?,
        endDateMillis: Long?,
        statusFilter: CajaDrawStatusFilter,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<BoothCajaDrawRow> {
        val startBound = startDateMillis?.let { startOfDayMillis(it, timeZone) }
        val endBound = endDateMillis?.let { endOfDayMillis(it, timeZone) }
        return rows.filter { row ->
            val inStart = startBound == null || row.shiftDateMillis >= startBound
            val inEnd = endBound == null || row.shiftDateMillis <= endBound
            val matchesStatus = when (statusFilter) {
                CajaDrawStatusFilter.ALL -> true
                CajaDrawStatusFilter.COLLECTED -> row.collectionStatus == CajaDrawCollectionStatus.COLLECTED
                CajaDrawStatusFilter.PENDING -> row.collectionStatus == CajaDrawCollectionStatus.PENDING
            }
            inStart && inEnd && matchesStatus
        }
    }

    /**
     * Computes KPI panel totals: total draws, sum of sales, sum of prizes, and
     * Caja en mano = totalSales - totalPrizes.
     */
    fun computeSummary(
        filteredRows: List<BoothCajaDrawRow>,
        dateScopedRows: List<BoothCajaDrawRow> = filteredRows
    ): SellerCajaSummary {
        val totalSales = roundMoney(filteredRows.sumOf { it.totalSales })
        val totalPrizes = roundMoney(filteredRows.sumOf { it.totalPrize })
        val sellerOwnSales = roundMoney(filteredRows.sumOf { it.sellerOwnSales })
        val rotatorSales = roundMoney(filteredRows.sumOf { it.rotatorSales })
        val rotatorPrizesPaid = roundMoney(filteredRows.sumOf { it.rotatorPrizesPaid })
        val rotatorNetMovement = roundMoney(filteredRows.sumOf { it.rotatorNetMovement })
        return SellerCajaSummary(
            totalDraws = filteredRows.size,
            totalSales = totalSales,
            totalPrizes = totalPrizes,
            cajaEnMano = roundMoney(totalSales - totalPrizes - rotatorNetMovement),
            collectedCount = dateScopedRows.count { it.collectionStatus == CajaDrawCollectionStatus.COLLECTED },
            pendingCount = dateScopedRows.count { it.collectionStatus == CajaDrawCollectionStatus.PENDING },
            sellerOwnSales = sellerOwnSales,
            rotatorSales = rotatorSales,
            rotatorPrizesPaid = rotatorPrizesPaid,
            rotatorNetMovement = rotatorNetMovement
        )
    }

    /**
     * Computes the Seller Caja Accounting Overview ("Resumen Contable"):
     * - Dinero en mano por retirar = Suma Ventas Sorteos No Cobrados − Premios Sorteos No Cobrados − Comisión de Venta (− Mov. Rotador si aplica)
     * - Total premios de sorteos no cobrados
     * - Total premios pagados de sorteos no cobrados
     * - Total dinero de tickets no pagados de sorteos cobrados
     * - Total comisión de venta por sorteos no cobrados
     */
    fun computeSellerAccountingOverview(
        allBoothDrawRows: List<BoothCajaDrawRow>,
        pendingTicketsInCollectedDraws: List<PendingPayoutInCollectedDrawTicket>,
        sellerCompensationType: CompensationType,
        sellerCommissionPct: Double
    ): SellerCajaAccountingOverview {
        val pendingRows = allBoothDrawRows.filter { it.collectionStatus == CajaDrawCollectionStatus.PENDING }
        val uncollectedTotalSales = roundMoney(pendingRows.sumOf { it.totalSales })
        val uncollectedSellerOwnSales = roundMoney(pendingRows.sumOf { it.sellerOwnSales })
        val uncollectedTotalPrizes = roundMoney(pendingRows.sumOf { it.totalPrize })
        val uncollectedPaidPrizes = roundMoney(pendingRows.sumOf { it.paidPrize })
        val uncollectedRotatorNet = roundMoney(pendingRows.sumOf { it.rotatorNetMovement })
        val safeCommPct = if (sellerCompensationType == CompensationType.PERCENTAGE) {
            sellerCommissionPct.coerceIn(0.0, 100.0)
        } else {
            0.0
        }
        val uncollectedCommission = CollectionInvoiceEngine.computeSellerCommissionDeduction(
            totalSales = uncollectedSellerOwnSales,
            compensationType = sellerCompensationType,
            commissionPct = safeCommPct
        )
        val cashInHandToWithdraw = roundMoney(
            uncollectedTotalSales - uncollectedTotalPrizes - uncollectedCommission - uncollectedRotatorNet
        )
        val unpaidCollectedAmount = roundMoney(pendingTicketsInCollectedDraws.sumOf { it.prizeAmount })

        return SellerCajaAccountingOverview(
            uncollectedDrawsCount = pendingRows.size,
            uncollectedTotalSales = uncollectedTotalSales,
            uncollectedSellerOwnSales = uncollectedSellerOwnSales,
            uncollectedTotalPrizes = uncollectedTotalPrizes,
            uncollectedPaidPrizes = uncollectedPaidPrizes,
            uncollectedSalesCommission = uncollectedCommission,
            uncollectedRotatorNetMovement = uncollectedRotatorNet,
            cashInHandToWithdraw = cashInHandToWithdraw,
            unpaidTicketsInCollectedDrawsCount = pendingTicketsInCollectedDraws.size,
            unpaidTicketsInCollectedDrawsAmount = unpaidCollectedAmount,
            sellerCompensationType = sellerCompensationType,
            sellerCommissionPct = safeCommPct
        )
    }

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    /**
     * Computes the full collected-draws financial breakdown for the Seller Caja top panel:
     * - Balance = Suma de Ventas − Suma de Premios
     * - Dinero entregado al Administrador (`adminCashInflowAmount`)
     * - Dinero dejado por el Administrador al Vendedor (`adminCashOutflowAmount`)
     * - Pago generado por el Vendedor (`sellerCommissionAmount`)
     * - Descuento total (`sellerDiscountAmount`)
     */
    fun computeCollectedSettlementSummary(
        collectedRows: List<BoothCajaDrawRow>,
        paidInvoices: List<CollectionInvoiceEntity>,
        sellerCompensationType: CompensationType = CompensationType.FIXED,
        sellerCommissionPct: Double = 0.0
    ): CollectedDrawsSettlementSummary {
        val onlyCollected = collectedRows.filter { it.collectionStatus == CajaDrawCollectionStatus.COLLECTED }
        if (onlyCollected.isEmpty()) {
            return CollectedDrawsSettlementSummary(
                salesMinusPrizesBalance = 0.0,
                deliveredToAdminAmount = 0.0,
                leftByAdminToSellerAmount = 0.0,
                sellerPayGeneratedAmount = 0.0,
                totalSellerDiscountAmount = 0.0,
                matchedInvoiceCount = 0
            )
        }

        val totalSales = roundMoney(onlyCollected.sumOf { it.totalSales })
        val totalPrizes = roundMoney(onlyCollected.sumOf { it.totalPrize })
        val salesMinusPrizes = roundMoney(totalSales - totalPrizes)

        val queriedKeys = onlyCollected.map { it.drawId to it.shiftDayKey }.toSet()
        val matchedInvoices = paidInvoices.filter { inv ->
            inv.isPaidOrBeyond && CollectionInvoiceEngine.parseDrawKeys(inv.includedDrawKeysCsv)
                .any { it in queriedKeys }
        }
        val coveredKeys = matchedInvoices
            .flatMap { CollectionInvoiceEngine.parseDrawKeys(it.includedDrawKeysCsv) }
            .toSet()

        var deliveredToAdmin = matchedInvoices.sumOf { it.adminCashInflowAmount }
        var leftByAdmin = matchedInvoices.sumOf { it.adminCashOutflowAmount }
        var sellerPay = matchedInvoices.sumOf { it.sellerCommissionAmount }
        val totalDiscounts = matchedInvoices.sumOf { it.sellerDiscountAmount }

        // Fallback for any legacy collected draws that were settled without a CollectionInvoiceEntity
        val uncoveredRows = onlyCollected.filter { (it.drawId to it.shiftDayKey) !in coveredKeys }
        if (uncoveredRows.isNotEmpty()) {
            val uncSales = uncoveredRows.sumOf { it.totalSales }
            val uncPrizes = uncoveredRows.sumOf { it.totalPrize }
            val uncComm = CollectionInvoiceEngine.computeSellerCommissionDeduction(
                totalSales = uncSales,
                compensationType = sellerCompensationType,
                commissionPct = sellerCommissionPct
            )
            val uncNet = roundMoney(uncSales - uncPrizes - uncComm)
            sellerPay += uncComm
            if (uncNet > 0.005) {
                deliveredToAdmin += uncNet
            } else if (uncNet < -0.005) {
                leftByAdmin += abs(uncNet)
            }
        }

        return CollectedDrawsSettlementSummary(
            salesMinusPrizesBalance = salesMinusPrizes,
            deliveredToAdminAmount = roundMoney(deliveredToAdmin),
            leftByAdminToSellerAmount = roundMoney(leftByAdmin),
            sellerPayGeneratedAmount = roundMoney(sellerPay),
            totalSellerDiscountAmount = roundMoney(totalDiscounts),
            matchedInvoiceCount = matchedInvoices.size
        )
    }

    /**
     * Returns all winning tickets in PENDING_PAYOUT ("Pendiente de Pago") belonging to this [booth]
     * (whether sold by a Seller or a Rotator) whose draw is already in COLLECTED ("Cobrado")
     * status by the Administrator.
     */
    fun findPendingPayoutTicketsInCollectedDraws(
        booth: BoothEntity?,
        tenantId: String,
        allBoothDrawRows: List<BoothCajaDrawRow>,
        tickets: List<TicketSaleEntity>,
        draws: List<DrawEntity>,
        users: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<PendingPayoutInCollectedDrawTicket> {
        if (booth == null) return emptyList()

        val collectedRowsByKey = allBoothDrawRows
            .filter { it.collectionStatus == CajaDrawCollectionStatus.COLLECTED }
            .associateBy { it.drawId to it.shiftDayKey }

        if (collectedRowsByKey.isEmpty()) return emptyList()

        val drawsById = draws.filter { it.tenantId == tenantId }.associateBy { it.id }
        val usersById = users.associateBy { it.id }
        val todayKey = FinishedDrawSnapshotBuilder.dayKeyOf(serverNowMillis, timeZone)

        val candidateBoothTickets = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                matchesBooth(t.boothId, t.boothCode, booth) &&
                (t.drawId to FinishedDrawSnapshotBuilder.dayKeyOf(t.createdAt, timeZone)) in collectedRowsByKey
        }

        return candidateBoothTickets
            .groupBy { it.ticketFolioUuid }
            .mapNotNull { (folioUuid, folioLines) ->
                val first = folioLines.minByOrNull { it.createdAt } ?: return@mapNotNull null
                val drawDayKey = FinishedDrawSnapshotBuilder.dayKeyOf(first.createdAt, timeZone)
                val collectedRow = collectedRowsByKey[first.drawId to drawDayKey] ?: return@mapNotNull null
                val draw = drawsById[first.drawId]

                val winningNumber = collectedRow.winningNumber
                    ?: SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                        draw = draw,
                        targetDateKey = drawDayKey,
                        dailyRegistry = dailyRegistry,
                        finishedRecords = persistedFinishedRecords,
                        todayKey = todayKey
                    )
                    ?: folioLines.firstNotNullOfOrNull { it.declaredWinningNumber?.trim()?.takeIf(String::isNotBlank)?.padStart(2, '0') }
                    ?: return@mapNotNull null

                val winningLines = folioLines.filter { it.number.trim().padStart(2, '0') == winningNumber }
                if (winningLines.isEmpty()) return@mapNotNull null

                // Only tickets genuinely still PENDING_PAYOUT ("Pendiente de Pago")
                val hasPendingLine = winningLines.any { line ->
                    !line.isPrizePaid && line.prizePayoutStatusEnum != PrizePayoutStatus.PAID
                }
                if (!hasPendingLine) return@mapNotNull null

                val safeMult = (collectedRow.payoutMultiplier.takeIf { it > 0.0 } ?: draw?.payoutMultiplier ?: 80.0)
                    .coerceAtLeast(1.0)
                val winningBet = winningLines.sumOf { it.amount }
                val prizeAmt = winningLines.sumOf { line ->
                    if (line.prizeAmount > 0.0) line.prizeAmount else line.amount * safeMult
                }

                val seller = usersById[first.sellerId]
                val roleLabel = if (seller?.roleEnum == UserRole.ROTATOR) "Rotador" else "Vendedor"
                val reclaimedMeta = folioLines.firstOrNull {
                    it.isPrizeReclaimedByAdmin || it.prizeReclaimedStatus.isNotBlank() || it.prizeReclaimedInvoiceFolio.isNotBlank()
                }
                val isReclaimed = folioLines.any { it.isPrizeReclaimedByAdmin }

                PendingPayoutInCollectedDrawTicket(
                    folioUuid = folioUuid,
                    shortFolio = SellerTicketsSearchEngine.formatShortTicketId(folioUuid),
                    qrCodeHash = first.qrCodeHash,
                    drawId = first.drawId,
                    drawName = collectedRow.drawName,
                    drawColorHex = collectedRow.drawColorHex,
                    drawDateKey = drawDayKey,
                    drawDateDisplay = collectedRow.displayDate,
                    winningNumber = winningNumber,
                    sellerName = seller?.fullName ?: roleLabel,
                    sellerRoleLabel = roleLabel,
                    customerCode = first.customerCode,
                    winningBetAmount = winningBet,
                    prizeAmount = prizeAmt,
                    createdAt = first.createdAt,
                    isPrizeReclaimedByAdmin = isReclaimed,
                    prizeReclaimedStatus = reclaimedMeta?.prizeReclaimedStatus.orEmpty(),
                    prizeReclaimedByAdminName = reclaimedMeta?.prizeReclaimedByAdminName.orEmpty(),
                    prizeReclaimedInvoiceFolio = reclaimedMeta?.prizeReclaimedInvoiceFolio.orEmpty(),
                    prizeReclaimedAt = reclaimedMeta?.prizeReclaimedAt
                )
            }
            .sortedWith(
                compareByDescending<PendingPayoutInCollectedDrawTicket> { it.drawDateKey }
                    .thenByDescending { it.createdAt }
            )
    }
}
