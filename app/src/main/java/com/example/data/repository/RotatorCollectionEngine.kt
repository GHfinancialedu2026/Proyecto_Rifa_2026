package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Aggregated draw-level row for a Rotator's activity in a specific (booth, draw, date).
 */
data class RotatorCollectionDrawRow(
    val rowKey: String,
    val dateKey: String,
    val displayDate: String,
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val winningNumber: String?,
    val ticketCount: Int,
    val playCount: Int,
    val totalSales: Double,
    val totalPrizesPaid: Double,
    val paidTicketsCount: Int,
    val netCash: Double,
    val isPendingCollection: Boolean,
    val isDrawFinished: Boolean = true,
    val collectedFolio: String = "",
    val collectedAt: Long? = null
)

/**
 * Searchable candidate summary card for a Rotator in the Admin's "Cobro Rotador" screen.
 */
data class RotatorCollectionCandidate(
    val rotatorId: String,
    val rotatorName: String,
    val rotatorUsername: String,
    val rotatorPhone: String,
    val isActive: Boolean,
    val assignedBoothsLabel: String,
    val pendingDrawsCount: Int,
    val pendingTicketsCount: Int,
    val pendingSalesTotal: Double,
    val pendingPrizesPaidTotal: Double,
    val pendingNetToCollect: Double,
    val totalHistoricalCollectedNet: Double,
    val collectionsCount: Int,
    val lastCollectionAt: Long?,
    val totalMovementsCount: Int,
    val pendingInvoicesCount: Int = 0,
    val awaitingAdminConfirmCount: Int = 0,
    val activeOpenDrawsCount: Int = 0,
    val activeOpenSalesTotal: Double = 0.0,
    val pendingCommissionDeduction: Double = 0.0
)

/**
 * Full workspace snapshot for a single selected Rotator inside Admin's "Cobro Rotador" module:
 * - Pending uncollected cash & FINISHED draws ready for the Administrator to require and receive.
 * - Automatic commission deduction if the Rotator operates under PERCENTAGE compensation.
 * - Active/open draws (not yet finished, strictly non-billable until finished).
 * - Previously collected draws, persisted invoices, and deleted invoice audit records.
 * - Complete chronological movement log (sales, prizes paid, voided tickets).
 */
data class RotatorCollectionWorkspace(
    val rotatorId: String,
    val rotatorName: String,
    val rotatorUsername: String,
    val rotatorPhone: String,
    val adminId: String,
    val adminName: String,
    val pendingDrawRows: List<RotatorCollectionDrawRow>,
    val collectedDrawRows: List<RotatorCollectionDrawRow>,
    val pendingSaleFolios: List<String>,
    val pendingPaidPrizeFolios: List<String>,
    val pendingPaidWinningTickets: List<RotatorPaidWinningTicketDetail>,
    val pendingTotalSoldTicketsCount: Int,
    val pendingTotalSales: Double,
    val pendingTotalPrizesPaid: Double,
    val pendingNetToCollect: Double,
    val pendingVoidedTicketsCount: Int,
    val pendingVoidedTicketsAmount: Double,
    val coveredBoothIds: List<String>,
    val coveredBoothNames: List<String>,
    val allMovements: List<RotatorActivityLogEntry>,
    val pastCollections: List<RotatorCashCollectionEntity>,
    val totalHistoricalSales: Double,
    val totalHistoricalPrizesPaid: Double,
    val totalHistoricalCollectedNet: Double,
    val rotatorCompensationType: CompensationType = CompensationType.FIXED,
    val rotatorCommissionPct: Double = 0.0,
    val pendingCommissionDeduction: Double = 0.0,
    val activeOpenDrawRows: List<RotatorCollectionDrawRow> = emptyList(),
    val activeOpenTotalSales: Double = 0.0,
    val activeOpenTotalPrizesPaid: Double = 0.0,
    val deletedCollections: List<DeletedRotatorCashCollectionEntity> = emptyList()
) {
    val hasPendingCashToCollect: Boolean
        get() = pendingSaleFolios.isNotEmpty() || pendingPaidPrizeFolios.isNotEmpty()

    val isCommissionRotator: Boolean
        get() = rotatorCompensationType == CompensationType.PERCENTAGE && rotatorCommissionPct > 0.0

    val pendingPaymentInvoices: List<RotatorCashCollectionEntity>
        get() = pastCollections.filter { !it.isPaid }

    val awaitingRotatorPaymentInvoices: List<RotatorCashCollectionEntity>
        get() = pastCollections.filter { it.isPendingRotatorPayment }

    val awaitingAdminConfirmInvoices: List<RotatorCashCollectionEntity>
        get() = pastCollections.filter { it.isAwaitingAdminConfirm }

    val paidInvoices: List<RotatorCashCollectionEntity>
        get() = pastCollections.filter { it.isPaid }

    val totalPendingInvoicesAmount: Double
        get() = (pendingPaymentInvoices.sumOf { it.netCollectedAmount } * 100.0).roundToInt() / 100.0

    val totalPaidInvoicesAmount: Double
        get() = (paidInvoices.sumOf { it.netCollectedAmount } * 100.0).roundToInt() / 100.0
}

/**
 * Parsed draw detail item stored inside a persisted [RotatorCashCollectionEntity] for audit/printing.
 */
data class PersistedRotatorCollectionDrawItem(
    val dateKey: String,
    val displayDate: String,
    val boothId: String,
    val boothName: String,
    val drawId: String,
    val drawName: String,
    val ticketCount: Int,
    val totalSales: Double,
    val totalPrizesPaid: Double,
    val netCash: Double
)

/**
 * Parsed paid winning ticket detail stored inside a persisted [RotatorCashCollectionEntity].
 */
data class PersistedRotatorPaidPrizeItem(
    val shortFolio: String,
    val drawDateDisplay: String,
    val drawName: String,
    val boothName: String,
    val winningNumber: String,
    val betAmount: Double,
    val prizePaidAmount: Double
)

/**
 * Pure deterministic domain engine for Administrator -> Rotator cash collection ("Cobro Rotador"),
 * movement auditing, and printable delivery/handover receipts.
 */
object RotatorCollectionEngine {

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun buildCollectionFolio(serverNowMillis: Long, rotatorName: String, sequenceSuffix: String): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(serverNowMillis))
        val cleanTag = rotatorName.filter { it.isLetterOrDigit() }.take(4).uppercase(Locale.US).ifBlank { "ROT" }
        return "CROT-$datePart-$cleanTag-${sequenceSuffix.uppercase(Locale.US)}"
    }

    /**
     * Resolves all Rotators visible to [actor] (Administrator sees rotators they created/manage
     * plus any rotator who operated in any of their assigned booths; Executives/Cashier see all tenant rotators).
     */
    fun buildRotatorCandidateList(
        actor: UserEntity,
        tenantId: String,
        users: List<UserEntity>,
        scopedBooths: List<BoothEntity>,
        allBooths: List<BoothEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        deletedTicketReports: List<DeletedTicketReportEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        pastCollections: List<RotatorCashCollectionEntity>,
        deletedCollections: List<DeletedRotatorCashCollectionEntity> = emptyList(),
        searchQuery: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<RotatorCollectionCandidate> {
        val allowedBoothIds = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
            scopedBooths.filter { it.adminId == actor.id }.map { it.id }.toSet()
        } else {
            allBooths.filter { it.tenantId == tenantId }.map { it.id }.toSet()
        }
        val boothsById = allBooths.associateBy { it.id }

        val tenantUsers = users.filter { it.tenantId == tenantId }
        val usersById = tenantUsers.associateBy { it.id }

        val rotatorIdsFromUsers = tenantUsers.filter { u ->
            u.roleEnum == UserRole.ROTATOR && (
                actor.roleEnum != UserRole.ADMINISTRATOR ||
                    u.administratorId == actor.id ||
                    u.createdByUserId == actor.id
                )
        }.map { it.id }

        val rotatorIdsFromAssignments = assignments.filter { a ->
            a.tenantId == tenantId &&
                (actor.roleEnum != UserRole.ADMINISTRATOR || a.adminId == actor.id || a.boothId in allowedBoothIds)
        }.map { it.rotatorId }

        val allRotatorRoleIds = tenantUsers.filter { it.roleEnum == UserRole.ROTATOR }.map { it.id }.toSet() +
            rotatorIdsFromAssignments.toSet()

        val rotatorIdsFromTickets = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.boothId in allowedBoothIds &&
                (t.sellerId in allRotatorRoleIds || t.prizePaidByUserId in allRotatorRoleIds)
        }.flatMap { t ->
            buildList {
                if (t.sellerId in allRotatorRoleIds) add(t.sellerId)
                if (t.prizePaidByUserId in allRotatorRoleIds) add(t.prizePaidByUserId)
            }
        }

        val rotatorIdsFromCollections = pastCollections.filter { c ->
            c.tenantId == tenantId &&
                (actor.roleEnum != UserRole.ADMINISTRATOR || c.adminId == actor.id)
        }.map { it.rotatorId }

        val candidateIds = (rotatorIdsFromUsers + rotatorIdsFromAssignments + rotatorIdsFromTickets + rotatorIdsFromCollections)
            .filter { it.isNotBlank() }
            .distinct()

        val normalizedQuery = searchQuery.trim().lowercase(Locale.US)

        return candidateIds.map { rotId ->
            val workspace = buildRotatorCollectionWorkspace(
                rotatorId = rotId,
                actor = actor,
                tenantId = tenantId,
                users = users,
                scopedBooths = scopedBooths,
                allBooths = allBooths,
                draws = draws,
                tickets = tickets,
                winningNumberSales = winningNumberSales,
                deletedTicketReports = deletedTicketReports,
                assignments = assignments,
                dailyRegistry = dailyRegistry,
                finishedRecords = finishedRecords,
                pastCollections = pastCollections,
                deletedCollections = deletedCollections,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            val rotUser = usersById[rotId]
            val assignedBoothNames = (
                workspace.coveredBoothNames +
                    assignments.filter { it.rotatorId == rotId && it.boothId in allowedBoothIds }
                        .mapNotNull { boothsById[it.boothId]?.name ?: it.boothName.takeIf(String::isNotBlank) }
                ).distinct()

            RotatorCollectionCandidate(
                rotatorId = rotId,
                rotatorName = workspace.rotatorName,
                rotatorUsername = workspace.rotatorUsername,
                rotatorPhone = workspace.rotatorPhone,
                isActive = rotUser?.isActive ?: true,
                assignedBoothsLabel = if (assignedBoothNames.isEmpty()) "Sin puesto con movimiento" else assignedBoothNames.joinToString(", "),
                pendingDrawsCount = workspace.pendingDrawRows.size,
                pendingTicketsCount = workspace.pendingTotalSoldTicketsCount,
                pendingSalesTotal = workspace.pendingTotalSales,
                pendingPrizesPaidTotal = workspace.pendingTotalPrizesPaid,
                pendingNetToCollect = workspace.pendingNetToCollect,
                totalHistoricalCollectedNet = workspace.totalHistoricalCollectedNet,
                collectionsCount = workspace.pastCollections.size,
                lastCollectionAt = workspace.pastCollections.maxOfOrNull { it.createdAt },
                totalMovementsCount = workspace.allMovements.size,
                pendingInvoicesCount = workspace.pendingPaymentInvoices.size,
                awaitingAdminConfirmCount = workspace.awaitingAdminConfirmInvoices.size,
                activeOpenDrawsCount = workspace.activeOpenDrawRows.size,
                activeOpenSalesTotal = workspace.activeOpenTotalSales,
                pendingCommissionDeduction = workspace.pendingCommissionDeduction
            )
        }.filter { c ->
            if (normalizedQuery.isBlank()) {
                true
            } else {
                c.rotatorName.lowercase(Locale.US).contains(normalizedQuery) ||
                    c.rotatorUsername.lowercase(Locale.US).contains(normalizedQuery) ||
                    c.rotatorPhone.lowercase(Locale.US).contains(normalizedQuery) ||
                    c.assignedBoothsLabel.lowercase(Locale.US).contains(normalizedQuery)
            }
        }.sortedWith(
            compareByDescending<RotatorCollectionCandidate> { it.awaitingAdminConfirmCount > 0 }
                .thenByDescending { abs(it.pendingNetToCollect) > 0.005 || it.pendingDrawsCount > 0 || it.pendingInvoicesCount > 0 }
                .thenByDescending { abs(it.pendingNetToCollect) }
                .thenByDescending { it.totalMovementsCount }
                .thenBy { it.rotatorName.lowercase(Locale.US) }
        )
    }

    /**
     * Builds the complete real-time collection & movement audit workspace for a single [rotatorId].
     */
    fun buildRotatorCollectionWorkspace(
        rotatorId: String,
        actor: UserEntity,
        tenantId: String,
        users: List<UserEntity>,
        scopedBooths: List<BoothEntity>,
        allBooths: List<BoothEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        deletedTicketReports: List<DeletedTicketReportEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        pastCollections: List<RotatorCashCollectionEntity>,
        deletedCollections: List<DeletedRotatorCashCollectionEntity> = emptyList(),
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorCollectionWorkspace {
        val usersById = users.associateBy { it.id }
        val boothsById = allBooths.associateBy { it.id }
        val drawsById = draws.filter { it.tenantId == tenantId }.associateBy { it.id }
        val todayKey = RotatorMovementReportEngine.dayKeyOf(serverNowMillis, timeZone)

        val allowedBoothIds = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
            scopedBooths.filter { it.adminId == actor.id }.map { it.id }.toSet()
        } else {
            allBooths.filter { it.tenantId == tenantId }.map { it.id }.toSet()
        }

        val rotUser = usersById[rotatorId]
        val rotatorCollections = pastCollections
            .filter { c ->
                c.tenantId == tenantId &&
                    c.rotatorId == rotatorId &&
                    (actor.roleEnum != UserRole.ADMINISTRATOR || c.adminId == actor.id)
            }
            .sortedByDescending { it.createdAt }
        val rotatorDeletedCollections = deletedCollections
            .filter { d ->
                d.tenantId == tenantId &&
                    d.rotatorId == rotatorId &&
                    (actor.roleEnum != UserRole.ADMINISTRATOR || d.adminId == actor.id)
            }
            .sortedByDescending { it.deletedAt }

        val finishedRecordKeys = finishedRecords
            .filter { it.tenantId == tenantId }
            .map { Triple(it.boothId, it.drawId, it.shiftDayKey) }
            .toSet()

        fun isDrawInstanceFinishedForBilling(boothId: String, drawId: String, dateKey: String): Boolean {
            if (Triple(boothId, drawId, dateKey) in finishedRecordKeys) return true
            val draw = drawsById[drawId]
            val winningNum = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                draw = draw,
                targetDateKey = dateKey,
                dailyRegistry = dailyRegistry,
                finishedRecords = finishedRecords,
                todayKey = todayKey
            )
            if (!winningNum.isNullOrBlank()) return true
            return RotatorAssignmentEngine.isDrawInstanceFinished(
                draw = draw,
                shiftDateKey = dateKey,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }

        val rotatorName = rotUser?.fullName?.takeIf { it.isNotBlank() }
            ?: assignments.firstOrNull { it.rotatorId == rotatorId }?.rotatorName?.takeIf { it.isNotBlank() }
            ?: rotatorCollections.firstOrNull()?.rotatorName?.takeIf { it.isNotBlank() }
            ?: "Rotador"
        val rotatorUsername = rotUser?.username.orEmpty()
        val rotatorPhone = rotUser?.whatsappContact.orEmpty()

        val alreadyCollectedSaleFolios = rotatorCollections.flatMap { it.collectedSaleFolioSet }.toSet()
        val alreadyCollectedPaidPrizeFolios = rotatorCollections.flatMap { it.collectedPaidPrizeFolioSet }.toSet()
        val lastCollectionTimestamp = rotatorCollections.maxOfOrNull { it.createdAt } ?: 0L

        // 1. All valid sales made by this Rotator in allowed booths
        val allRotatorSales = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.amount > 0.0 &&
                t.sellerId == rotatorId &&
                (allowedBoothIds.isEmpty() || t.boothId in allowedBoothIds)
        }

        val pendingSalesRows = allRotatorSales.filter { it.ticketFolioUuid !in alreadyCollectedSaleFolios }
        val collectedSalesRows = allRotatorSales.filter { it.ticketFolioUuid in alreadyCollectedSaleFolios }

        // 2. All winning tickets PAID by this Rotator in allowed booths
        val allPaidTicketsByRotator = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                t.prizePaidByUserId == rotatorId &&
                (allowedBoothIds.isEmpty() || t.boothId in allowedBoothIds)
        }

        val allTicketsByFolio = tickets
            .filter { it.tenantId == tenantId && !it.isVoided && !it.isPosDraft }
            .groupBy { it.ticketFolioUuid }

        data class PaidPrizeRecord(
            val detail: RotatorPaidWinningTicketDetail,
            val boothId: String,
            val boothName: String,
            val paidDayKey: String
        )

        val paidFromTickets = allPaidTicketsByRotator
            .groupBy { it.ticketFolioUuid }
            .map { (folioUuid, rows) ->
                val first = rows.first()
                val fullFolioRows = allTicketsByFolio[folioUuid].orEmpty().ifEmpty { rows }
                val draw = drawsById[first.drawId]
                val booth = boothsById[first.boothId]
                val drawDateKey = RotatorMovementReportEngine.dayKeyOf(first.createdAt, timeZone)
                val paidAt = rows.maxOfOrNull { it.prizePaidAt ?: it.createdAt } ?: first.createdAt
                val paidAmt = rows.sumOf { line ->
                    when {
                        line.prizePaidAmount > 0.0 -> line.prizePaidAmount
                        line.prizeAmount > 0.0 -> line.prizeAmount
                        else -> line.amount * (draw?.payoutMultiplier ?: 80.0)
                    }
                }
                val winningNums = rows.map { it.number }.distinct().joinToString(", ")
                val numbersSummary = fullFolioRows.joinToString(", ") {
                    "${it.number}(C$${"%.0f".format(Locale.US, it.amount)})"
                }
                val originalSellerName = usersById[first.sellerId]?.fullName ?: "Vendedor"
                PaidPrizeRecord(
                    detail = RotatorPaidWinningTicketDetail(
                        folioUuid = folioUuid,
                        shortFolio = folioUuid.take(8).uppercase(Locale.US),
                        drawId = first.drawId,
                        drawName = draw?.name ?: "Sorteo",
                        drawDateKey = drawDateKey,
                        drawDateDisplay = RotatorMovementReportEngine.displayDateKey(drawDateKey),
                        winningNumber = winningNums,
                        numbersSummary = numbersSummary,
                        betAmount = rows.sumOf { it.amount },
                        prizePaidAmount = roundMoney(paidAmt),
                        paidAt = paidAt,
                        paidNote = rows.firstOrNull { it.prizePaidNote.isNotBlank() }?.prizePaidNote.orEmpty(),
                        originalSellerName = originalSellerName
                    ),
                    boothId = first.boothId,
                    boothName = booth?.name ?: first.boothName.ifBlank { "Puesto" },
                    paidDayKey = RotatorMovementReportEngine.dayKeyOf(paidAt, timeZone)
                )
            }

        val coveredPaidFolios = paidFromTickets.map { it.detail.folioUuid }.toSet()
        val paidFromWinRegistry = winningNumberSales
            .filter { w ->
                w.tenantId == tenantId &&
                    w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                    w.paidByUserId == rotatorId &&
                    w.ticketFolioUuid !in coveredPaidFolios &&
                    (allowedBoothIds.isEmpty() || w.boothId in allowedBoothIds)
            }
            .groupBy { it.ticketFolioUuid }
            .map { (folioUuid, rows) ->
                val first = rows.first()
                val draw = drawsById[first.drawId]
                val booth = boothsById[first.boothId]
                val paidAt = rows.maxOfOrNull { it.paidAt ?: it.saleCreatedAt } ?: first.saleCreatedAt
                PaidPrizeRecord(
                    detail = RotatorPaidWinningTicketDetail(
                        folioUuid = folioUuid,
                        shortFolio = folioUuid.take(8).uppercase(Locale.US),
                        drawId = first.drawId,
                        drawName = draw?.name ?: first.drawName,
                        drawDateKey = first.drawDateKey,
                        drawDateDisplay = RotatorMovementReportEngine.displayDateKey(first.drawDateKey),
                        winningNumber = rows.map { it.winningNumber }.distinct().joinToString(", "),
                        numbersSummary = rows.joinToString(", ") {
                            "${it.winningNumber}(C$${"%.0f".format(Locale.US, it.betAmount)})"
                        },
                        betAmount = rows.sumOf { it.betAmount },
                        prizePaidAmount = roundMoney(rows.sumOf { it.prizeAmount }),
                        paidAt = paidAt,
                        paidNote = rows.firstOrNull { it.paidNote.isNotBlank() }?.paidNote.orEmpty(),
                        originalSellerName = first.sellerName.ifBlank { usersById[first.sellerId]?.fullName ?: "Vendedor" }
                    ),
                    boothId = first.boothId,
                    boothName = booth?.name ?: first.boothName.ifBlank { "Puesto" },
                    paidDayKey = RotatorMovementReportEngine.dayKeyOf(paidAt, timeZone)
                )
            }

        val allPaidPrizeRecords = (paidFromTickets + paidFromWinRegistry)
            .sortedByDescending { it.detail.paidAt }

        val pendingPaidRecords = allPaidPrizeRecords.filter { it.detail.folioUuid !in alreadyCollectedPaidPrizeFolios }
        val collectedPaidRecords = allPaidPrizeRecords.filter { it.detail.folioUuid in alreadyCollectedPaidPrizeFolios }

        // 3. All ticket voids by this Rotator in allowed booths
        val allRotatorVoids = deletedTicketReports.filter { d ->
            d.tenantId == tenantId &&
                d.deletedByUserId == rotatorId &&
                (allowedBoothIds.isEmpty() || d.boothId in allowedBoothIds)
        }
        val pendingVoids = allRotatorVoids.filter { it.deletedAt > lastCollectionTimestamp }

        // Helper to group sales + paid prizes into draw rows
        data class DrawGroupKey(val boothId: String, val drawId: String, val dateKey: String)

        fun buildDrawRows(
            salesSubset: List<TicketSaleEntity>,
            paidSubset: List<PaidPrizeRecord>,
            isPending: Boolean,
            isFinished: Boolean
        ): List<RotatorCollectionDrawRow> {
            val salesByKey = salesSubset.groupBy { t ->
                DrawGroupKey(t.boothId, t.drawId, RotatorMovementReportEngine.dayKeyOf(t.createdAt, timeZone))
            }
            val paidByKey = paidSubset.groupBy { p ->
                DrawGroupKey(p.boothId, p.detail.drawId, p.detail.drawDateKey)
            }
            val keys = (salesByKey.keys + paidByKey.keys).distinct()
            return keys.map { key ->
                val sRows = salesByKey[key].orEmpty()
                val pRows = paidByKey[key].orEmpty()
                val booth = boothsById[key.boothId]
                val draw = drawsById[key.drawId]
                val winningNum = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                    draw = draw,
                    targetDateKey = key.dateKey,
                    dailyRegistry = dailyRegistry,
                    finishedRecords = finishedRecords,
                    todayKey = todayKey
                )
                val salesAmt = roundMoney(sRows.sumOf { it.amount })
                val prizesPaidAmt = roundMoney(pRows.sumOf { it.detail.prizePaidAmount })
                val net = roundMoney(salesAmt - prizesPaidAmt)
                val matchingCol = if (!isPending) {
                    val sampleSaleFolios = sRows.map { it.ticketFolioUuid }.toSet()
                    val samplePaidFolios = pRows.map { it.detail.folioUuid }.toSet()
                    rotatorCollections.firstOrNull { col ->
                        val colSale = col.collectedSaleFolioSet
                        val colPaid = col.collectedPaidPrizeFolioSet
                        sampleSaleFolios.any { it in colSale } || samplePaidFolios.any { it in colPaid }
                    }
                } else null

                val prefix = when {
                    !isPending -> "C"
                    isFinished -> "P"
                    else -> "O"
                }

                RotatorCollectionDrawRow(
                    rowKey = "${prefix}_${key.boothId}_${key.drawId}_${key.dateKey}",
                    dateKey = key.dateKey,
                    displayDate = RotatorMovementReportEngine.displayDateKey(key.dateKey),
                    boothId = key.boothId,
                    boothName = booth?.name ?: sRows.firstOrNull()?.boothName ?: pRows.firstOrNull()?.boothName ?: "Puesto",
                    boothCode = booth?.displayBoothCode ?: sRows.firstOrNull()?.boothCode.orEmpty(),
                    drawId = key.drawId,
                    drawName = draw?.name ?: pRows.firstOrNull()?.detail?.drawName ?: "Sorteo",
                    drawColorHex = draw?.colorHex ?: 0xFF1565C0,
                    cutoffTime = draw?.cutoffTime.orEmpty(),
                    winningNumber = winningNum,
                    ticketCount = sRows.map { it.ticketFolioUuid }.distinct().size,
                    playCount = sRows.size,
                    totalSales = salesAmt,
                    totalPrizesPaid = prizesPaidAmt,
                    paidTicketsCount = pRows.size,
                    netCash = net,
                    isPendingCollection = isPending,
                    isDrawFinished = isFinished,
                    collectedFolio = matchingCol?.collectionFolio.orEmpty(),
                    collectedAt = matchingCol?.createdAt
                )
            }.sortedWith(
                compareByDescending<RotatorCollectionDrawRow> { it.dateKey }
                    .thenBy { it.cutoffTime }
                    .thenBy { it.drawName.lowercase(Locale.US) }
            )
        }

        // Strict Business Rule: Administrator may ONLY require/bill FINISHED draws from the Rotator.
        // Draws still open/active remain in `activeOpenDrawRows` (non-billable until finished).
        val billablePendingSalesRows = pendingSalesRows.filter { t ->
            val dKey = RotatorMovementReportEngine.dayKeyOf(t.createdAt, timeZone)
            isDrawInstanceFinishedForBilling(t.boothId, t.drawId, dKey)
        }
        val openActiveSalesRows = pendingSalesRows.filter { t ->
            val dKey = RotatorMovementReportEngine.dayKeyOf(t.createdAt, timeZone)
            !isDrawInstanceFinishedForBilling(t.boothId, t.drawId, dKey)
        }
        val billablePendingPaidRecords = pendingPaidRecords.filter { rec ->
            isDrawInstanceFinishedForBilling(rec.boothId, rec.detail.drawId, rec.detail.drawDateKey)
        }
        val openActivePaidRecords = pendingPaidRecords.filter { rec ->
            !isDrawInstanceFinishedForBilling(rec.boothId, rec.detail.drawId, rec.detail.drawDateKey)
        }

        val pendingDrawRows = buildDrawRows(billablePendingSalesRows, billablePendingPaidRecords, isPending = true, isFinished = true)
        val activeOpenDrawRows = buildDrawRows(openActiveSalesRows, openActivePaidRecords, isPending = true, isFinished = false)
        val collectedDrawRows = buildDrawRows(collectedSalesRows, collectedPaidRecords, isPending = false, isFinished = true)

        val pendingTotalSales = roundMoney(billablePendingSalesRows.sumOf { it.amount })
        val pendingTotalPrizesPaid = roundMoney(billablePendingPaidRecords.sumOf { it.detail.prizePaidAmount })

        // Automatic commission deduction if Rotator is on PERCENTAGE compensation
        val rotCompType = rotUser?.compEnum ?: CompensationType.FIXED
        val rotCommissionPct = if (rotCompType == CompensationType.PERCENTAGE) {
            (rotUser?.commissionPct ?: 0.0).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val pendingCommissionDeduction = if (rotCompType == CompensationType.PERCENTAGE && rotCommissionPct > 0.0) {
            roundMoney(pendingTotalSales * (rotCommissionPct / 100.0))
        } else {
            0.0
        }
        val pendingNetToCollect = roundMoney(pendingTotalSales - pendingTotalPrizesPaid - pendingCommissionDeduction)

        val pendingSaleFolios = billablePendingSalesRows.map { it.ticketFolioUuid }.distinct()
        val pendingPaidPrizeFolios = billablePendingPaidRecords.map { it.detail.folioUuid }.distinct()
        val activeOpenTotalSales = roundMoney(openActiveSalesRows.sumOf { it.amount })
        val activeOpenTotalPrizesPaid = roundMoney(openActivePaidRecords.sumOf { it.detail.prizePaidAmount })

        // 4. Complete chronological movement log (Sales + Prizes Paid + Voids)
        val movements = mutableListOf<RotatorActivityLogEntry>()

        allRotatorSales.groupBy { it.ticketFolioUuid }.forEach { (folioUuid, rows) ->
            val first = rows.first()
            val drawName = drawsById[first.drawId]?.name ?: "Sorteo"
            val boothName = boothsById[first.boothId]?.name ?: first.boothName.ifBlank { "Puesto" }
            val dateDisp = RotatorMovementReportEngine.displayDateKey(
                RotatorMovementReportEngine.dayKeyOf(first.createdAt, timeZone)
            )
            val numsSummary = rows.joinToString(", ") {
                "${it.number}(C$${"%.0f".format(Locale.US, it.amount)})"
            }
            val collectedTag = if (folioUuid in alreadyCollectedSaleFolios) "Cobrado" else "Pendiente"
            movements.add(
                RotatorActivityLogEntry(
                    id = "SALE_$folioUuid",
                    timestamp = rows.maxOfOrNull { it.createdAt } ?: first.createdAt,
                    type = RotatorActivityType.SALE,
                    drawName = "$drawName • $boothName",
                    folioShort = folioUuid.take(8).uppercase(Locale.US),
                    summary = "Números: $numsSummary",
                    amount = roundMoney(rows.sumOf { it.amount }),
                    detailNote = "$dateDisp • $collectedTag • ${first.paymentEnum.labelEs}"
                )
            )
        }

        allPaidPrizeRecords.forEach { rec ->
            val paid = rec.detail
            val collectedTag = if (paid.folioUuid in alreadyCollectedPaidPrizeFolios) "Cobrado" else "Pendiente"
            movements.add(
                RotatorActivityLogEntry(
                    id = "PAY_${paid.folioUuid}",
                    timestamp = paid.paidAt,
                    type = RotatorActivityType.PRIZE_PAYOUT,
                    drawName = "${paid.drawName} • ${rec.boothName}",
                    folioShort = paid.shortFolio,
                    summary = "Nº Ganador ${paid.winningNumber} • Apostado ${formatNetCordobas(paid.betAmount)}",
                    amount = paid.prizePaidAmount,
                    detailNote = buildString {
                        append("Sorteo ${paid.drawDateDisplay} • $collectedTag")
                        if (paid.paidNote.isNotBlank()) append(" • ${paid.paidNote}")
                    }
                )
            )
        }

        allRotatorVoids.forEach { v ->
            val boothName = boothsById[v.boothId]?.name ?: v.boothName.ifBlank { "Puesto" }
            val dateDisp = RotatorMovementReportEngine.displayDateKey(
                RotatorMovementReportEngine.dayKeyOf(v.deletedAt, timeZone)
            )
            movements.add(
                RotatorActivityLogEntry(
                    id = "VOID_${v.id}",
                    timestamp = v.deletedAt,
                    type = RotatorActivityType.TICKET_VOID,
                    drawName = "${v.drawName} • $boothName",
                    folioShort = v.ticketFolioUuid.take(8).uppercase(Locale.US),
                    summary = "Eliminado: ${v.numbersSummary}",
                    amount = roundMoney(v.totalAmount),
                    detailNote = "$dateDisp • ${v.reason.ifBlank { "Anulación de boleto por rotador" }}"
                )
            )
        }

        val coveredBoothIds = (pendingDrawRows.map { it.boothId } + activeOpenDrawRows.map { it.boothId } + collectedDrawRows.map { it.boothId })
            .filter { it.isNotBlank() }
            .distinct()
        val coveredBoothNames = coveredBoothIds.mapNotNull { id ->
            boothsById[id]?.name
                ?: pendingDrawRows.firstOrNull { it.boothId == id }?.boothName
                ?: activeOpenDrawRows.firstOrNull { it.boothId == id }?.boothName
                ?: collectedDrawRows.firstOrNull { it.boothId == id }?.boothName
        }.distinct()

        val resolvedAdminUser = if (actor.roleEnum == UserRole.ROTATOR) {
            val adminIdCandidate = rotUser?.administratorId?.takeIf { it.isNotBlank() }
                ?: rotUser?.createdByUserId?.takeIf { it.isNotBlank() }
                ?: assignments.firstOrNull { it.rotatorId == rotatorId && it.adminId.isNotBlank() }?.adminId
                ?: coveredBoothIds.firstNotNullOfOrNull { id -> boothsById[id]?.adminId?.takeIf { it.isNotBlank() } }
                ?: rotatorCollections.firstOrNull { it.adminId.isNotBlank() }?.adminId
            adminIdCandidate?.let { usersById[it] }
        } else {
            actor
        }
        val resolvedAdminId = resolvedAdminUser?.id
            ?: rotUser?.administratorId?.takeIf { it.isNotBlank() }
            ?: assignments.firstOrNull { it.rotatorId == rotatorId && it.adminId.isNotBlank() }?.adminId
            ?: rotatorCollections.firstOrNull { it.adminId.isNotBlank() }?.adminId
            ?: actor.id
        val resolvedAdminName = resolvedAdminUser?.fullName?.takeIf { it.isNotBlank() }
            ?: assignments.firstOrNull { it.rotatorId == rotatorId && it.adminName.isNotBlank() }?.adminName
            ?: rotatorCollections.firstOrNull { it.adminName.isNotBlank() }?.adminName
            ?: "Administrador Asignado"

        return RotatorCollectionWorkspace(
            rotatorId = rotatorId,
            rotatorName = rotatorName,
            rotatorUsername = rotatorUsername,
            rotatorPhone = rotatorPhone,
            adminId = resolvedAdminId,
            adminName = resolvedAdminName,
            pendingDrawRows = pendingDrawRows,
            collectedDrawRows = collectedDrawRows,
            pendingSaleFolios = pendingSaleFolios,
            pendingPaidPrizeFolios = pendingPaidPrizeFolios,
            pendingPaidWinningTickets = billablePendingPaidRecords.map { it.detail },
            pendingTotalSoldTicketsCount = pendingSaleFolios.size,
            pendingTotalSales = pendingTotalSales,
            pendingTotalPrizesPaid = pendingTotalPrizesPaid,
            pendingNetToCollect = pendingNetToCollect,
            pendingVoidedTicketsCount = pendingVoids.size,
            pendingVoidedTicketsAmount = roundMoney(pendingVoids.sumOf { it.totalAmount }),
            coveredBoothIds = coveredBoothIds,
            coveredBoothNames = coveredBoothNames,
            allMovements = movements.sortedByDescending { it.timestamp },
            pastCollections = rotatorCollections,
            totalHistoricalSales = roundMoney(allRotatorSales.sumOf { it.amount }),
            totalHistoricalPrizesPaid = roundMoney(allPaidPrizeRecords.sumOf { it.detail.prizePaidAmount }),
            totalHistoricalCollectedNet = roundMoney(rotatorCollections.filter { it.isPaid }.sumOf { it.netCollectedAmount }),
            rotatorCompensationType = rotCompType,
            rotatorCommissionPct = rotCommissionPct,
            pendingCommissionDeduction = pendingCommissionDeduction,
            activeOpenDrawRows = activeOpenDrawRows,
            activeOpenTotalSales = activeOpenTotalSales,
            activeOpenTotalPrizesPaid = activeOpenTotalPrizesPaid,
            deletedCollections = rotatorDeletedCollections
        )
    }

    fun encodeDrawKeys(rows: List<RotatorCollectionDrawRow>): String =
        rows.joinToString(",") { "${it.boothId}|${it.drawId}|${it.dateKey}" }

    fun encodeDrawDetails(rows: List<RotatorCollectionDrawRow>): String =
        rows.joinToString("\n") { r ->
            val safeBooth = r.boothName.replace("|", "-").replace("\n", " ")
            val safeDraw = r.drawName.replace("|", "-").replace("\n", " ")
            "${r.dateKey}|${r.displayDate}|${r.boothId}|$safeBooth|${r.drawId}|$safeDraw|${r.ticketCount}|${"%.2f".format(Locale.US, r.totalSales)}|${"%.2f".format(Locale.US, r.totalPrizesPaid)}|${"%.2f".format(Locale.US, r.netCash)}"
        }

    fun parseDrawDetails(csv: String): List<PersistedRotatorCollectionDrawItem> {
        if (csv.isBlank()) return emptyList()
        return csv.split("\n").mapNotNull { line ->
            val p = line.split("|")
            if (p.size >= 10) {
                PersistedRotatorCollectionDrawItem(
                    dateKey = p[0],
                    displayDate = p[1],
                    boothId = p[2],
                    boothName = p[3],
                    drawId = p[4],
                    drawName = p[5],
                    ticketCount = p[6].toIntOrNull() ?: 0,
                    totalSales = p[7].toDoubleOrNull() ?: 0.0,
                    totalPrizesPaid = p[8].toDoubleOrNull() ?: 0.0,
                    netCash = p[9].toDoubleOrNull() ?: 0.0
                )
            } else null
        }
    }

    fun encodePaidPrizeDetails(
        paidTickets: List<RotatorPaidWinningTicketDetail>,
        boothsByDrawIdFallback: Map<String, String> = emptyMap()
    ): String = paidTickets.joinToString("\n") { p ->
        val safeDraw = p.drawName.replace("|", "-").replace("\n", " ")
        val safeBooth = (boothsByDrawIdFallback[p.drawId] ?: "Puesto").replace("|", "-").replace("\n", " ")
        "${p.shortFolio}|${p.drawDateDisplay}|$safeDraw|$safeBooth|${p.winningNumber}|${"%.2f".format(Locale.US, p.betAmount)}|${"%.2f".format(Locale.US, p.prizePaidAmount)}"
    }

    fun parsePaidPrizeDetails(csv: String): List<PersistedRotatorPaidPrizeItem> {
        if (csv.isBlank()) return emptyList()
        return csv.split("\n").mapNotNull { line ->
            val p = line.split("|")
            if (p.size >= 7) {
                PersistedRotatorPaidPrizeItem(
                    shortFolio = p[0],
                    drawDateDisplay = p[1],
                    drawName = p[2],
                    boothName = p[3],
                    winningNumber = p[4],
                    betAmount = p[5].toDoubleOrNull() ?: 0.0,
                    prizePaidAmount = p[6].toDoubleOrNull() ?: 0.0
                )
            } else null
        }
    }

    /**
     * Builds thermal/System-Print delivery report lines for a persisted [RotatorCashCollectionEntity]
     * audit receipt.
     */
    fun buildPrintableDeliveryReportLines(
        record: RotatorCashCollectionEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        val drawItems = parseDrawDetails(record.includedDrawDetailsCsv)
        val prizeItems = parsePaidPrizeDetails(record.paidPrizeDetailsCsv)
        return buildList {
            add("REPORTE DE ENTREGA • COBRO ROTADOR")
            add("Folio Auditoría: ${record.collectionFolio}")
            add("Estado Factura: ${record.collectionStatusEnum.labelEs}")
            add("Fecha Emisión: ${fmt.format(Date(record.createdAt))}")
            record.rotatorPaidAt?.let { add("Pago Rotador: ${fmt.format(Date(it))}") }
            record.adminConfirmedAt?.let { add("Confirmación Admin: ${fmt.format(Date(it))}") }
            add("Entorno: ${if (record.isExternalRental) "Externo (BD Aislada)" else "Corporativo Interno"}")
            add("--------------------------------")
            add("Rotador: ${record.rotatorName}${if (record.rotatorUsername.isNotBlank()) " (@${record.rotatorUsername})" else ""}")
            add("Recibe (Admin): ${record.adminName}")
            add("Puesto(s): ${record.boothNamesSummary.ifBlank { "—" }}")
            add("--------------------------------")
            add("1. DETALLE DE SORTEOS VENDIDOS (${record.includedDrawsCount}):")
            if (drawItems.isEmpty()) {
                add("   Sin sorteos con ventas en este corte.")
            } else {
                drawItems.forEach { d ->
                    add("   ${d.displayDate} ${d.drawName} (${d.boothName})")
                    add("     Bol: ${d.ticketCount} | Vta: ${formatNetCordobas(d.totalSales)} | PrmPag: -${formatNetCordobas(d.totalPrizesPaid)}")
                }
            }
            add("--------------------------------")
            add("2. PREMIOS PAGADOS POR ROTADOR (${record.paidWinningTicketsCount}):")
            if (prizeItems.isEmpty()) {
                add("   Sin premios pagados descontados.")
            } else {
                prizeItems.forEach { p ->
                    add("   #${p.shortFolio} ${p.drawDateDisplay} ${p.drawName} N°${p.winningNumber}: -${formatNetCordobas(p.prizePaidAmount)}")
                }
            }
            add("--------------------------------")
            add("3. LIQUIDACIÓN DE ENTREGA:")
            add("   (+) Total Ventas Rotador:   ${formatNetCordobas(record.totalSales)}")
            add("   (-) Premios Pagados:       -${formatNetCordobas(record.totalPrizesPaid)}")
            if (record.commissionDeductionAmount > 0.005) {
                add("   (-) Comisión Rot. (${"%.1f".format(Locale.US, record.commissionPct)}%): -${formatNetCordobas(record.commissionDeductionAmount)}")
            }
            val expenseDiscounts = record.parsedExpenseDiscounts
            if (expenseDiscounts.isNotEmpty() || record.rotatorExpenseDiscountTotal > 0.005) {
                add("   (-) Descuentos Rotador:    -${formatNetCordobas(record.rotatorExpenseDiscountTotal)}")
                expenseDiscounts.forEach { d ->
                    val desc = if (d.detail.isNotBlank()) " (${d.detail})" else ""
                    add("       • ${d.category.labelEs}$desc: -${formatNetCordobas(d.amount)}")
                }
            }
            record.rotatorModifiedDeliveryAmount?.let { modAmt ->
                add("   (*) Entrega Modif. Rotador: ${formatNetCordobas(modAmt)}")
                if (record.rotatorDeliveryModificationNote.isNotBlank()) {
                    add("       Nota modif.: ${record.rotatorDeliveryModificationNote}")
                }
            }
            if (record.netCollectedAmount >= 0.0) {
                add("   (=) TOTAL ENTREGA ADMIN:    ${formatNetCordobas(record.netCollectedAmount)}")
            } else {
                add("   (=) REEMBOLSO AL ROTADOR:  -${formatNetCordobas(abs(record.netCollectedAmount))}")
            }
            add("--------------------------------")
            add("4. CONTROL Y AUDITORÍA:")
            add("   Boletos vendidos:   ${record.totalSoldTicketsCount}")
            add("   Premios pagados:    ${record.paidWinningTicketsCount}")
            add("   Boletos eliminados: ${record.voidedTicketsCount} (${formatNetCordobas(record.voidedTicketsAmount)})")
            if (record.notes.isNotBlank()) {
                add("   Obs.: ${record.notes}")
            }
            add("--------------------------------")
            add("Firma Rotador: _____________________")
            add("Firma Admin Recibe: ________________")
        }
    }

    /**
     * Builds thermal/System-Print preview report lines for a Rotator's current pending balance
     * of FINISHED draws before or during handover.
     */
    fun buildPrintableLivePendingReportLines(
        workspace: RotatorCollectionWorkspace,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        return buildList {
            add("REPORTE PENDIENTE DE ENTREGA • ROTADOR")
            add("Estado: SORTEOS TERMINADOS PENDIENTES")
            add("Fecha Consulta: ${fmt.format(Date(serverNowMillis))}")
            add("--------------------------------")
            add("Rotador: ${workspace.rotatorName}${if (workspace.rotatorUsername.isNotBlank()) " (@${workspace.rotatorUsername})" else ""}")
            add("Admin Asignado: ${workspace.adminName}")
            add("Puesto(s): ${workspace.coveredBoothNames.joinToString(", ").ifBlank { "—" }}")
            add("--------------------------------")
            add("1. SORTEOS TERMINADOS PENDIENTES (${workspace.pendingDrawRows.size}):")
            if (workspace.pendingDrawRows.isEmpty()) {
                add("   Sin sorteos terminados pendientes de cobro.")
            } else {
                workspace.pendingDrawRows.forEach { d ->
                    add("   ${d.displayDate} ${d.drawName} (${d.boothName})")
                    add("     Bol: ${d.ticketCount} | Vta: ${formatNetCordobas(d.totalSales)} | PrmPag: -${formatNetCordobas(d.totalPrizesPaid)} | Neto: ${formatNetCordobas(d.netCash)}")
                }
            }
            add("--------------------------------")
            add("2. PREMIOS PAGADOS POR ROTADOR (${workspace.pendingPaidWinningTickets.size}):")
            if (workspace.pendingPaidWinningTickets.isEmpty()) {
                add("   Sin premios pagados pendientes.")
            } else {
                workspace.pendingPaidWinningTickets.forEach { p ->
                    add("   #${p.shortFolio} ${p.drawDateDisplay} ${p.drawName} N°${p.winningNumber}: -${formatNetCordobas(p.prizePaidAmount)}")
                }
            }
            add("--------------------------------")
            add("3. RESUMEN DE DINERO EN PODER DEL ROTADOR:")
            add("   (+) Total Ventas Terminados: ${formatNetCordobas(workspace.pendingTotalSales)}")
            add("   (-) Premios Pagados:        -${formatNetCordobas(workspace.pendingTotalPrizesPaid)}")
            if (workspace.pendingCommissionDeduction > 0.005) {
                add("   (-) Comisión Rot. (${"%.1f".format(Locale.US, workspace.rotatorCommissionPct)}%): -${formatNetCordobas(workspace.pendingCommissionDeduction)}")
            }
            if (workspace.pendingNetToCollect >= 0.0) {
                add("   (=) TOTAL A REQUERIR:       ${formatNetCordobas(workspace.pendingNetToCollect)}")
            } else {
                add("   (=) SALDO A FAVOR ROTADOR: -${formatNetCordobas(abs(workspace.pendingNetToCollect))}")
            }
            add("--------------------------------")
            add("Firma Rotador: _____________________")
            add("Firma Admin Recibe: ________________")
        }
    }

    /**
     * Builds printable audit lines for a deleted Rotator invoice record.
     */
    fun buildPrintableDeletedRotatorInvoiceLines(
        deleted: DeletedRotatorCashCollectionEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        return buildList {
            add("AUDITORÍA • FACTURA ROTADOR ELIMINADA")
            add("Folio Auditoría: ${deleted.auditFolio}")
            add("Factura Eliminada: ${deleted.originalCollectionFolio}")
            add("Estado Anterior: ${deleted.previousStatusEnum.labelEs}")
            add("Fecha Eliminación: ${fmt.format(Date(deleted.deletedAt))}")
            add("Eliminada por: ${deleted.deletedByName} (${deleted.deletedByRole})")
            add("Motivo: ${deleted.deletionReason}")
            add("--------------------------------")
            add("Rotador: ${deleted.rotatorName}")
            add("Administrador: ${deleted.adminName}")
            add("Puesto(s): ${deleted.boothNamesSummary.ifBlank { "—" }}")
            add("Sorteos restaurados: ${deleted.includedDrawsCount}")
            add("--------------------------------")
            add("Ventas: ${formatNetCordobas(deleted.totalSales)}")
            add("Premios Pagados: -${formatNetCordobas(deleted.totalPrizesPaid)}")
            if (deleted.commissionDeductionAmount > 0.005) {
                add("Comisión (${"%.1f".format(Locale.US, deleted.commissionPct)}%): -${formatNetCordobas(deleted.commissionDeductionAmount)}")
            }
            if (deleted.rotatorExpenseDiscountTotal > 0.005) {
                add("Descuentos Rotador: -${formatNetCordobas(deleted.rotatorExpenseDiscountTotal)}")
            }
            add("Total Factura Anulada: ${formatNetCordobas(deleted.netCollectedAmount)}")
        }
    }
}
