package com.example.data.repository

import com.example.data.local.*
import com.example.security.SecurityConstants
import java.util.TimeZone

/**
 * Pure, deterministic synchronization engine executed whenever Owner or Management assigns
 * or modifies an official winning number for a finished Internal System draw on a specific date.
 *
 * Responsibilities:
 * 1. Strictly filters Internal System sales (`tenantId == TENANT_INTERNAL`, non-external booths/users)
 *    matching BOTH the target draw AND the exact target date (`targetDateKey`).
 * 2. Updates ALL matching internal `TicketSaleEntity` sales records:
 *    - Winning number lines: sets `declaredWinningNumber`, `prizeAmount`, and `prizePayoutStatus = PENDING_PAYOUT`
 *      ("Pendiente de Pago"), preserving `PAID` only if already paid for the exact same winning number.
 *    - Non-winning lines: sets `declaredWinningNumber`, clears `prizeAmount = 0.0`, and marks `NO_WINNER`
 *      (cleanly reverting any previously pending winners when the winning number is modified).
 * 3. Creates or modifies a dedicated `WinningNumberSaleEntity` record in "Pendiente de Pago" for EVERY
 *    matching internal winning number sale line (and flags obsolete records from a superseded winning number
 *    for removal).
 * 4. Builds/updates the persistent `ExecutiveWinningDrawSummaryEntity` for Owner & Management capturing:
 *    - Quantity of winning tickets (distinct winning folios) by date & draw
 *    - Total prize sum
 *    - Quantity of Internal booths that sold the winning number
 *    - Total quantity of Internal booths
 */
object InternalWinningPayoutSyncEngine {

    /**
     * Regla General:
     * Solo se puede cambiar el estado de un número ganador si su estado actual es
     * [PrizePayoutStatus.PENDING_PAYOUT] ("Pendiente de Pago").
     */
    fun canChangeWinningNumberStatus(
        currentStatus: PrizePayoutStatus,
        isPrizePaid: Boolean = false,
        isVoided: Boolean = false
    ): Boolean = !isVoided && !isPrizePaid && currentStatus.canChangeWinningNumberStatus()

    /**
     * Valida la Regla General antes de permitir cualquier cambio de estado en líneas ganadoras.
     * Rechaza cualquier transición si alguna línea ganadora (o su registro en `winning_number_sales`)
     * NO se encuentra estrictamente en estado [PrizePayoutStatus.PENDING_PAYOUT] ("Pendiente de Pago").
     */
    fun validateWinningLinesStatusChange(
        winningLines: List<TicketSaleEntity>,
        existingWinningSales: List<WinningNumberSaleEntity> = emptyList()
    ): Result<Unit> {
        if (winningLines.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "Regla general: No se encontraron líneas del número ganador en estado 'Pendiente de Pago'."
                )
            )
        }
        val winningSaleByTicketId = existingWinningSales.associateBy { it.ticketSaleId }
        for (line in winningLines) {
            if (line.isVoided) {
                return Result.failure(
                    IllegalStateException(
                        "Regla general: Solo se puede cambiar el estado de un número ganador si su estado actual es 'Pendiente de Pago'. Este boleto se encuentra anulado."
                    )
                )
            }
            val currentLineStatus = if (line.isPrizePaid) PrizePayoutStatus.PAID else line.prizePayoutStatusEnum
            if (!canChangeWinningNumberStatus(currentLineStatus, isPrizePaid = line.isPrizePaid, isVoided = line.isVoided)) {
                return Result.failure(
                    IllegalStateException(
                        "Regla general: Solo se puede cambiar el estado de un número ganador si su estado actual es 'Pendiente de Pago' (estado actual del Nº ${line.number.padStart(2, '0')}: '${currentLineStatus.labelEs}')."
                    )
                )
            }
            val existingSale = winningSaleByTicketId[line.id]
            if (existingSale != null && !existingSale.canChangePayoutStatus) {
                return Result.failure(
                    IllegalStateException(
                        "Regla general: Solo se puede cambiar el estado de un número ganador si su estado actual es 'Pendiente de Pago' (estado registrado del Nº ${line.number.padStart(2, '0')}: '${existingSale.payoutStatusEnum.labelEs}')."
                    )
                )
            }
        }
        return Result.success(Unit)
    }

    data class SyncPlan(
        val updatedTickets: List<TicketSaleEntity>,
        val winningNumberSalesToUpsert: List<WinningNumberSaleEntity>,
        val obsoleteWinningSaleIdsToDelete: List<String>,
        val executiveSummary: ExecutiveWinningDrawSummaryEntity,
        val matchedInternalSalesCount: Int,
        val winningTicketCount: Int,
        val pendingPayoutTicketCount: Int,
        val totalPrizeAmount: Double,
        val internalBoothsWithWinnerCount: Int,
        val totalInternalBoothsCount: Int
    )

    fun summaryIdFor(drawId: String, drawDateKey: String): String = "${drawId}_$drawDateKey"

    fun winningSaleRecordIdFor(drawId: String, drawDateKey: String, ticketSaleId: String): String =
        "${drawId}_${drawDateKey}_$ticketSaleId"

    fun isInternalBooth(booth: BoothEntity): Boolean =
        booth.tenantId == SecurityConstants.TENANT_INTERNAL && !booth.isExternalRental

    private fun normalizeTwoDigitNumber(raw: String): String =
        raw.filter { it.isDigit() }.padStart(2, '0').takeLast(2)

    fun buildSyncPlan(
        actor: UserEntity,
        declaredDraw: DrawEntity,
        dailyIdentifier: String,
        winningNumber: String,
        targetDateKey: String,
        targetDateMillis: Long,
        allDraws: List<DrawEntity>,
        allBooths: List<BoothEntity>,
        allUsers: List<UserEntity>,
        allTickets: List<TicketSaleEntity>,
        existingWinningSalesForDrawAndDate: List<WinningNumberSaleEntity>,
        existingSummary: ExecutiveWinningDrawSummaryEntity?,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): SyncPlan {
        val cleanWinner = normalizeTwoDigitNumber(winningNumber)
        val safeMultiplier = declaredDraw.payoutMultiplier.coerceAtLeast(1.0)
        val drawById = allDraws.associateBy { it.id }
        val boothById = allBooths.associateBy { it.id }
        val userById = allUsers.associateBy { it.id }

        val internalBooths = allBooths.filter { isInternalBooth(it) }
        val totalInternalBoothsCount = internalBooths.size

        fun matchesInternalDraw(ticketDrawId: String): Boolean {
            if (ticketDrawId == declaredDraw.id) return true
            val ticketDraw = drawById[ticketDrawId] ?: return false
            return ticketDraw.tenantId == SecurityConstants.TENANT_INTERNAL &&
                ticketDraw.name.trim().equals(declaredDraw.name.trim(), ignoreCase = true)
        }

        fun isInternalValidSale(ticket: TicketSaleEntity): Boolean {
            if (ticket.isVoided || ticket.amount <= 0.0) return false
            if (ticket.tenantId != SecurityConstants.TENANT_INTERNAL) return false
            val booth = boothById[ticket.boothId]
            if (booth != null && booth.isExternalRental) return false
            val seller = userById[ticket.sellerId]
            if (seller != null && seller.isExternalRental) return false
            return true
        }

        // 1. All internal non-voided sales records matching this EXACT draw AND date
        val matchingInternalTickets = allTickets.filter { ticket ->
            isInternalValidSale(ticket) &&
                matchesInternalDraw(ticket.drawId) &&
                DailyDrawRegistryBuilder.dayKeyOf(ticket.createdAt, timeZone) == targetDateKey
        }

        val existingWinningById = existingWinningSalesForDrawAndDate.associateBy { it.id }
        val existingWinningByTicketId = existingWinningSalesForDrawAndDate.associateBy { it.ticketSaleId }
        val updatedTickets = mutableListOf<TicketSaleEntity>()
        val winningSalesToUpsert = mutableListOf<WinningNumberSaleEntity>()
        val winningFolios = LinkedHashSet<String>()
        val pendingPayoutFolios = LinkedHashSet<String>()
        val boothsWithWinner = LinkedHashSet<String>()
        var totalWinningBet = 0.0
        var totalPrizeSum = 0.0
        var winningPlayLinesCount = 0

        matchingInternalTickets.forEach { ticket ->
            val normalizedTicketNum = normalizeTwoDigitNumber(ticket.number)
            val isWinnerLine = normalizedTicketNum == cleanWinner
            val existingWinSaleByTicket = existingWinningByTicketId[ticket.id]
            val isLockedAlreadyPaid = ticket.isPrizePaid ||
                ticket.prizePayoutStatusEnum == PrizePayoutStatus.PAID ||
                existingWinSaleByTicket?.payoutStatusEnum == PrizePayoutStatus.PAID

            if (isWinnerLine) {
                val linePrize = ticket.amount * safeMultiplier
                val targetStatus = if (isLockedAlreadyPaid) {
                    PrizePayoutStatus.PAID.name
                } else {
                    PrizePayoutStatus.PENDING_PAYOUT.name
                }

                // Regla General: si el número ganador ya está en estado Pagado (≠ Pendiente de Pago),
                // su estado y metadatos de pago permanecen inmutables.
                val updatedTicket = if (isLockedAlreadyPaid) {
                    ticket.copy(
                        declaredWinningNumber = ticket.declaredWinningNumber?.takeIf { it.isNotBlank() } ?: cleanWinner,
                        prizeAmount = if (ticket.prizeAmount > 0.0) ticket.prizeAmount else linePrize,
                        prizePaidAmount = if (ticket.prizePaidAmount > 0.0) ticket.prizePaidAmount else linePrize,
                        prizePayoutStatus = PrizePayoutStatus.PAID.name,
                        isPrizePaid = true,
                        prizePaidAt = ticket.prizePaidAt ?: existingWinSaleByTicket?.paidAt
                    )
                } else {
                    ticket.copy(
                        declaredWinningNumber = cleanWinner,
                        prizeAmount = linePrize,
                        prizePaidAmount = 0.0,
                        prizePaidByUserId = "",
                        prizePaidByName = "",
                        prizePaidByRole = "",
                        prizePaidNote = "",
                        prizePayoutStatus = targetStatus,
                        isPrizePaid = false,
                        prizePaidAt = null
                    )
                }
                updatedTickets.add(updatedTicket)

                val booth = boothById[ticket.boothId]
                val seller = userById[ticket.sellerId]
                val recordId = winningSaleRecordIdFor(declaredDraw.id, targetDateKey, ticket.id)
                val existingWinSale = existingWinningById[recordId] ?: existingWinSaleByTicket

                winningSalesToUpsert.add(
                    if (isLockedAlreadyPaid && existingWinSale != null) {
                        existingWinSale
                    } else {
                        WinningNumberSaleEntity(
                            id = recordId,
                            tenantId = SecurityConstants.TENANT_INTERNAL,
                            ticketSaleId = ticket.id,
                            ticketFolioUuid = ticket.ticketFolioUuid,
                            qrCodeHash = ticket.qrCodeHash,
                            drawId = declaredDraw.id,
                            drawName = declaredDraw.name,
                            drawDateKey = targetDateKey,
                            drawDateMillis = targetDateMillis,
                            boothId = ticket.boothId,
                            boothCode = ticket.boothCode.ifBlank { booth?.displayBoothCode.orEmpty() },
                            boothName = ticket.boothName.ifBlank { booth?.name ?: "Puesto" },
                            sellerId = ticket.sellerId,
                            sellerName = seller?.fullName ?: "Vendedor",
                            sellerRole = seller?.role ?: UserRole.SELLER.name,
                            winningNumber = cleanWinner,
                            betAmount = ticket.amount,
                            payoutMultiplier = safeMultiplier,
                            prizeAmount = if (isLockedAlreadyPaid && ticket.prizeAmount > 0.0) ticket.prizeAmount else linePrize,
                            payoutStatus = targetStatus,
                            paidAt = if (isLockedAlreadyPaid) (ticket.prizePaidAt ?: existingWinSale?.paidAt) else null,
                            paidByUserId = if (isLockedAlreadyPaid) {
                                ticket.prizePaidByUserId.ifBlank { existingWinSale?.paidByUserId.orEmpty() }
                            } else {
                                ""
                            },
                            paidByName = if (isLockedAlreadyPaid) {
                                ticket.prizePaidByName.ifBlank { existingWinSale?.paidByName.orEmpty() }
                            } else {
                                ""
                            },
                            paidByRole = if (isLockedAlreadyPaid) {
                                ticket.prizePaidByRole.ifBlank { existingWinSale?.paidByRole.orEmpty() }
                            } else {
                                ""
                            },
                            paidNote = if (isLockedAlreadyPaid) {
                                ticket.prizePaidNote.ifBlank { existingWinSale?.paidNote.orEmpty() }
                            } else {
                                ""
                            },
                            saleCreatedAt = ticket.createdAt,
                            updatedAt = serverNowMillis
                        )
                    }
                )

                winningPlayLinesCount++
                totalWinningBet += ticket.amount
                totalPrizeSum += linePrize
                winningFolios += ticket.ticketFolioUuid
                if (targetStatus == PrizePayoutStatus.PENDING_PAYOUT.name) {
                    pendingPayoutFolios += ticket.ticketFolioUuid
                }
                if (ticket.boothId.isNotBlank() && (booth == null || isInternalBooth(booth))) {
                    boothsWithWinner += ticket.boothId
                }
            } else if (!isLockedAlreadyPaid) {
                // Regla General: solo los números ganadores en "Pendiente de Pago" (o líneas sin premio)
                // pueden cambiar de estado al modificarse el número ganador; un ganador ya PAGADO
                // jamás se modifica ni se revierte.
                val updatedTicket = ticket.copy(
                    declaredWinningNumber = cleanWinner,
                    prizeAmount = 0.0,
                    prizePaidAmount = 0.0,
                    prizePaidByUserId = "",
                    prizePaidByName = "",
                    prizePaidByRole = "",
                    prizePaidNote = "",
                    prizePayoutStatus = PrizePayoutStatus.NO_WINNER.name,
                    isPrizePaid = false,
                    prizePaidAt = null
                )
                updatedTickets.add(updatedTicket)
            }
        }

        val activeWinningRecordIds = winningSalesToUpsert.map { it.id }.toSet()
        // Regla General: únicamente se eliminan registros obsoletos cuyo estado es Pendiente de Pago;
        // los números ganadores ya Pagados se conservan intactos.
        val obsoleteIdsToDelete = existingWinningSalesForDrawAndDate
            .filter { it.id !in activeWinningRecordIds && it.canChangePayoutStatus }
            .map { it.id }

        val summary = ExecutiveWinningDrawSummaryEntity(
            id = summaryIdFor(declaredDraw.id, targetDateKey),
            tenantId = SecurityConstants.TENANT_INTERNAL,
            dailyIdentifier = dailyIdentifier.ifBlank {
                existingSummary?.dailyIdentifier.orEmpty().ifBlank {
                    DailyDrawRegistryBuilder.generateDailyIdentifier(declaredDraw.id, targetDateKey)
                }
            },
            drawId = declaredDraw.id,
            drawName = declaredDraw.name,
            drawColorHex = declaredDraw.colorHex,
            cutoffTime = declaredDraw.cutoffTime,
            drawDateKey = targetDateKey,
            drawDateMillis = targetDateMillis,
            winningNumber = cleanWinner,
            payoutMultiplier = safeMultiplier,
            winningTicketCount = winningFolios.size,
            winningPlayLinesCount = winningPlayLinesCount,
            pendingPayoutTicketCount = pendingPayoutFolios.size,
            totalWinningBetAmount = totalWinningBet,
            totalPrizeAmount = totalPrizeSum,
            internalBoothsWithWinnerCount = boothsWithWinner.size,
            totalInternalBoothsCount = totalInternalBoothsCount,
            updatedByUserId = actor.id,
            updatedByName = actor.fullName,
            updatedByRole = actor.role,
            createdAt = existingSummary?.createdAt ?: serverNowMillis,
            updatedAt = serverNowMillis
        )

        return SyncPlan(
            updatedTickets = updatedTickets,
            winningNumberSalesToUpsert = winningSalesToUpsert,
            obsoleteWinningSaleIdsToDelete = obsoleteIdsToDelete,
            executiveSummary = summary,
            matchedInternalSalesCount = updatedTickets.size,
            winningTicketCount = winningFolios.size,
            pendingPayoutTicketCount = pendingPayoutFolios.size,
            totalPrizeAmount = totalPrizeSum,
            internalBoothsWithWinnerCount = boothsWithWinner.size,
            totalInternalBoothsCount = totalInternalBoothsCount
        )
    }
}
