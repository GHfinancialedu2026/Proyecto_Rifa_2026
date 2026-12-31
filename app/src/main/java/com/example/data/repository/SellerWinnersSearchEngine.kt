package com.example.data.repository

import com.example.data.local.*
import java.util.TimeZone

enum class SellerWinnersTabMode(val labelEs: String) {
    PENDING("Pendientes por Pagar"),
    PAID("Pagados")
}

/**
 * Grouped winning ticket (by ticketFolioUuid) belonging to a booth, date, and draw.
 * Tracks all played lines, the matching winning line(s), exact prize amount, and payment state.
 */
data class WinningTicketGroup(
    val folioUuid: String,
    val shortTicketId: String,
    val qrCodeHash: String,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val raffleName: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val drawCutoffTime: String,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val payoutMultiplier: Double,
    val winningNumber: String,
    val sellerId: String,
    val sellerName: String,
    val sellerRole: UserRole,
    val sellerRoleLabel: String,
    val customerCode: String,
    val customerNameEnc: String,
    val paymentMethod: PaymentMethod,
    val currency: CurrencyCode,
    val allItems: List<CartLineItem>,
    val winningItems: List<CartLineItem>,
    val ticketTotalBet: Double,
    val winningBetAmount: Double,
    val prizeAmount: Double,
    val isPrizePaid: Boolean,
    val prizePaidAt: Long?,
    val prizePaidByName: String,
    val prizePaidByRole: UserRole?,
    val prizePaidNote: String,
    val createdAt: Long,
    val belongsToCurrentBooth: Boolean = true,
    /**
     * Internal authoritative TicketSaleEntity.id values for the winning number line(s).
     * SECURITY: Never display these IDs (or their formatted NUM-XXXX-XXXX codes) in digital UI.
     */
    val winningLineSaleIds: List<String> = emptyList(),
    val prizePayoutStatus: PrizePayoutStatus = if (isPrizePaid) PrizePayoutStatus.PAID else PrizePayoutStatus.PENDING_PAYOUT,
    val isPrizeReclaimedByAdmin: Boolean = false,
    val prizeReclaimedStatus: String = "",
    val prizeReclaimedByAdminName: String = "",
    val prizeReclaimedInvoiceFolio: String = "",
    val prizeReclaimedAt: Long? = null
) {
    /** Regla General: solo se puede cambiar el estado de un número ganador si está en Pendiente de Pago. */
    val canChangeStatus: Boolean
        get() = !isPrizePaid && prizePayoutStatus == PrizePayoutStatus.PENDING_PAYOUT
}

data class QrWinnerLookupResult(
    val ticket: WinningTicketGroup,
    val verifiedWinningNumberId: String
)

data class PhysicalWinnerVerificationResult(
    val ticket: WinningTicketGroup,
    val verifiedViaQr: Boolean,
    val rawQrPayload: String,
    val manualWinningNumberId: String
)

/**
 * Summary contributor row (Seller or Rotator) who sold winning tickets in the searched booth/date/draw.
 */
data class WinningTicketContributor(
    val userId: String,
    val fullName: String,
    val role: UserRole,
    val roleLabel: String,
    val pendingCount: Int,
    val paidCount: Int
)

/**
 * Full search result for Winning Tickets of a Booth on a given Date and Draw.
 */
data class SellerWinnersSearchResult(
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val draw: DrawEntity?,
    val dateKey: String,
    val dateDisplay: String,
    val winningNumber: String?,
    val isDrawFinished: Boolean,
    val drawStatusLabel: String,
    val contributors: List<WinningTicketContributor>,
    val pendingTickets: List<WinningTicketGroup>,
    val paidTickets: List<WinningTicketGroup>,
    val pendingCount: Int,
    val paidCount: Int,
    val pendingPrizeTotal: Double,
    val paidPrizeTotal: Double,
    val totalWinnersCount: Int,
    val totalPrizeAmount: Double,
    val hasResults: Boolean
)

/**
 * System-wide / scoped financial evaluation of winning tickets separating paid vs pending prizes.
 */
data class FinancePrizeEvaluation(
    val declaredPrizeTotal: Double,
    val paidTicketsCount: Int,
    val paidPrizeTotal: Double,
    val pendingTicketsCount: Int,
    val pendingPrizeTotal: Double
) {
    val totalWinningTicketsCount: Int get() = paidTicketsCount + pendingTicketsCount
}

/**
 * Per-booth pending vs paid prize breakdown for Admin-to-Cashier cash collection handovers.
 */
data class BoothPendingPrizeSummary(
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val adminId: String,
    val pendingTicketsCount: Int,
    val pendingPrizeTotal: Double,
    val paidTicketsCount: Int,
    val paidPrizeTotal: Double
)

/**
 * Aggregated pending-prize handover summary used by Administrators, Cashier (Caja),
 * Management, and Owner to ensure unpaid winning prize money is required by the Administrator
 * and delivered to Caja alongside booth cash collections.
 */
data class AdminPendingPrizeHandoverSummary(
    val totalPendingTicketsCount: Int,
    val totalPendingPrizeAmount: Double,
    val alreadyDeliveredToCajaAmount: Double,
    val alreadyDeliveredToCajaTickets: Int,
    val remainingPendingPrizesToDeliver: Double,
    val totalPaidTicketsCount: Int,
    val totalPaidPrizeAmount: Double,
    val boothBreakdown: List<BoothPendingPrizeSummary>
)

object SellerWinnersSearchEngine {

    /**
     * Global anti-fraud policy:
     * ONLY the Business Owner (`UserRole.OWNER`) is permitted to view the unique sold-number ID
     * (`NUM-XXXX-XXXX`) in digital consultation of Internal System booth sales.
     * All other roles (Management, Administrator, Cashier, HR, Seller, Rotator) are strictly denied.
     */
    fun canUserViewSoldNumberUniqueId(
        actor: UserEntity?,
        isInternalBooth: Boolean
    ): Boolean {
        return actor != null && actor.roleEnum == UserRole.OWNER && isInternalBooth
    }

    /**
     * Resolves the official 2-digit winning number for [draw] on [targetDateKey] (`yyyy-MM-dd`):
     * 1. Daily Draw Registry entry for (drawId, targetDateKey)
     * 2. Persisted Finished Draw Records for (drawId, targetDateKey)
     * 3. Current DrawEntity.winningNumber if [targetDateKey] matches [todayKey] (or no daily registry exists yet)
     */
    fun resolveWinningNumberForDrawOnDate(
        draw: DrawEntity?,
        targetDateKey: String,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        todayKey: String
    ): String? {
        if (draw == null) return null

        val fromRegistry = dailyRegistry
            .firstOrNull {
                it.drawId == draw.id &&
                    it.drawDateKey == targetDateKey &&
                    !it.winningNumber.isNullOrBlank()
            }
            ?.winningNumber
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.padStart(2, '0')
        if (fromRegistry != null) return fromRegistry

        val fromFinished = finishedRecords
            .firstOrNull {
                it.drawId == draw.id &&
                    it.shiftDayKey == targetDateKey &&
                    !it.winningNumber.isNullOrBlank()
            }
            ?.winningNumber
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.padStart(2, '0')
        if (fromFinished != null) return fromFinished

        if (targetDateKey == todayKey) {
            return draw.winningNumber
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.padStart(2, '0')
        }
        return null
    }

    /**
     * Searches all winning tickets for [booth] (matching booth ID or unique boothCode, including tickets
     * sold by both Sellers and Rotators) for [selectedDateMillis] and [drawId].
     */
    fun searchBoothWinnersByDateAndDraw(
        booth: BoothEntity?,
        selectedDateMillis: Long,
        drawId: String,
        draws: List<DrawEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): SellerWinnersSearchResult {
        val targetDateKey = SellerTicketsSearchEngine.dayKeyOf(selectedDateMillis, timeZone)
        val targetDateDisplay = SellerTicketsSearchEngine.displayDateOf(selectedDateMillis, timeZone)
        val todayKey = SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, timeZone)
        val draw = draws.firstOrNull { it.id == drawId }
        val winningNumber = resolveWinningNumberForDrawOnDate(
            draw = draw,
            targetDateKey = targetDateKey,
            dailyRegistry = dailyRegistry,
            finishedRecords = finishedRecords,
            todayKey = todayKey
        ) ?: allTenantTickets
            .firstOrNull { t ->
                !t.isVoided &&
                    t.drawId == drawId &&
                    SellerTicketsSearchEngine.dayKeyOf(t.createdAt, timeZone) == targetDateKey &&
                    !t.declaredWinningNumber.isNullOrBlank()
            }
            ?.declaredWinningNumber
            ?.trim()
            ?.padStart(2, '0')
        val isFinished = winningNumber != null ||
            SellerTicketsSearchEngine.isDrawFinishedForDate(draw, targetDateKey, serverNowMillis, timeZone)
        val statusLabel = when {
            draw == null -> "SIN SORTEO"
            winningNumber != null -> "GANADOR OFICIAL #$winningNumber"
            isFinished -> "FINALIZADO • SIN GANADOR"
            else -> "ACTIVO • CIERRE ${draw.cutoffTime}"
        }

        if (booth == null || draw == null || winningNumber == null) {
            return SellerWinnersSearchResult(
                boothId = booth?.id.orEmpty(),
                boothCode = booth?.displayBoothCode.orEmpty(),
                boothName = booth?.name.orEmpty(),
                draw = draw,
                dateKey = targetDateKey,
                dateDisplay = targetDateDisplay,
                winningNumber = winningNumber,
                isDrawFinished = isFinished,
                drawStatusLabel = statusLabel,
                contributors = emptyList(),
                pendingTickets = emptyList(),
                paidTickets = emptyList(),
                pendingCount = 0,
                paidCount = 0,
                pendingPrizeTotal = 0.0,
                paidPrizeTotal = 0.0,
                totalWinnersCount = 0,
                totalPrizeAmount = 0.0,
                hasResults = false
            )
        }

        val usersById = allUsers.associateBy { it.id }
        val targetBoothCode = booth.boothCode.trim()
        val matchingLines = allTenantTickets.filter { t ->
            if (t.isVoided) return@filter false
            val matchesBooth = t.boothId == booth.id ||
                (targetBoothCode.isNotBlank() && t.boothCode.equals(targetBoothCode, ignoreCase = true))
            matchesBooth &&
                t.drawId == draw.id &&
                SellerTicketsSearchEngine.dayKeyOf(t.createdAt, timeZone) == targetDateKey
        }

        val winningGroups = matchingLines
            .groupBy { it.ticketFolioUuid }
            .mapNotNull { (folioUuid, lines) ->
                buildWinningGroupIfWinner(
                    folioUuid = folioUuid,
                    lines = lines,
                    draw = draw,
                    winningNumber = winningNumber,
                    booth = booth,
                    currentBoothId = booth.id,
                    currentBoothCode = targetBoothCode,
                    usersById = usersById,
                    dateKey = targetDateKey,
                    dateDisplay = targetDateDisplay
                )
            }

        val pendingTickets = winningGroups
            .filter { !it.isPrizePaid }
            .sortedByDescending { it.createdAt }

        val paidTickets = winningGroups
            .filter { it.isPrizePaid }
            .sortedByDescending { it.prizePaidAt ?: it.createdAt }

        val contributors = winningGroups
            .groupBy { it.sellerId }
            .values
            .map { userTickets ->
                val sample = userTickets.first()
                WinningTicketContributor(
                    userId = sample.sellerId,
                    fullName = sample.sellerName,
                    role = sample.sellerRole,
                    roleLabel = sample.sellerRoleLabel,
                    pendingCount = userTickets.count { !it.isPrizePaid },
                    paidCount = userTickets.count { it.isPrizePaid }
                )
            }
            .sortedWith(
                compareByDescending<WinningTicketContributor> { it.pendingCount + it.paidCount }
                    .thenBy { it.fullName }
            )

        val pendingPrizeTotal = pendingTickets.sumOf { it.prizeAmount }
        val paidPrizeTotal = paidTickets.sumOf { it.prizeAmount }

        return SellerWinnersSearchResult(
            boothId = booth.id,
            boothCode = booth.displayBoothCode,
            boothName = booth.name,
            draw = draw,
            dateKey = targetDateKey,
            dateDisplay = targetDateDisplay,
            winningNumber = winningNumber,
            isDrawFinished = isFinished,
            drawStatusLabel = statusLabel,
            contributors = contributors,
            pendingTickets = pendingTickets,
            paidTickets = paidTickets,
            pendingCount = pendingTickets.size,
            paidCount = paidTickets.size,
            pendingPrizeTotal = pendingPrizeTotal,
            paidPrizeTotal = paidPrizeTotal,
            totalWinnersCount = winningGroups.size,
            totalPrizeAmount = pendingPrizeTotal + paidPrizeTotal,
            hasResults = winningGroups.isNotEmpty()
        )
    }

    /**
     * Returns ALL winning tickets still pending payout (`!isPrizePaid`) belonging to [booth]
     * (matching booth ID or unique boothCode, including tickets sold by both Sellers and Rotators)
     * across ALL dates and ALL draws, sorted newest first.
     */
    fun findAllPendingWinningTicketsForBooth(
        booth: BoothEntity?,
        draws: List<DrawEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<WinningTicketGroup> {
        if (booth == null) return emptyList()

        val targetBoothCode = booth.boothCode.trim()
        val boothTickets = allTenantTickets.filter { t ->
            !t.isVoided &&
                !t.isPosDraft &&
                (t.boothId == booth.id ||
                    (targetBoothCode.isNotBlank() && t.boothCode.equals(targetBoothCode, ignoreCase = true)))
        }
        if (boothTickets.isEmpty()) return emptyList()

        val drawsById = draws.associateBy { it.id }
        val usersById = allUsers.associateBy { it.id }
        val todayKey = SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, timeZone)

        // Cache resolved winning number per (drawId, dateKey)
        val winningNumberCache = HashMap<Pair<String, String>, String?>()

        return boothTickets
            .groupBy { it.ticketFolioUuid }
            .mapNotNull { (folioUuid, lines) ->
                val first = lines.minByOrNull { it.createdAt } ?: return@mapNotNull null
                val draw = drawsById[first.drawId] ?: return@mapNotNull null
                val dateKey = SellerTicketsSearchEngine.dayKeyOf(first.createdAt, timeZone)
                val cacheKey = draw.id to dateKey
                val winningNumber = winningNumberCache.getOrPut(cacheKey) {
                    resolveWinningNumberForDrawOnDate(
                        draw = draw,
                        targetDateKey = dateKey,
                        dailyRegistry = dailyRegistry,
                        finishedRecords = finishedRecords,
                        todayKey = todayKey
                    ) ?: lines.firstNotNullOfOrNull { line ->
                        line.declaredWinningNumber?.trim()?.takeIf(String::isNotBlank)?.padStart(2, '0')
                    }
                } ?: return@mapNotNull null

                val dateDisplay = SellerTicketsSearchEngine.displayDateOf(first.createdAt, timeZone)
                val group = buildWinningGroupIfWinner(
                    folioUuid = folioUuid,
                    lines = lines,
                    draw = draw,
                    winningNumber = winningNumber,
                    booth = booth,
                    currentBoothId = booth.id,
                    currentBoothCode = targetBoothCode,
                    usersById = usersById,
                    dateKey = dateKey,
                    dateDisplay = dateDisplay
                ) ?: return@mapNotNull null

                if (!group.isPrizePaid && group.prizePayoutStatus != PrizePayoutStatus.PAID) {
                    group
                } else {
                    null
                }
            }
            .sortedWith(
                compareByDescending<WinningTicketGroup> { it.drawDateKey }
                    .thenByDescending { it.createdAt }
            )
    }

    /**
     * Resolves a scanned QR code or Folio string into a [WinningTicketGroup] for immediate
     * inspection and payment state change inside the Ganadores screen.
     */
    fun findWinningTicketByQrOrFolio(
        rawInput: String,
        currentBooth: BoothEntity?,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<WinningTicketGroup> {
        val extracted = TicketReplicationEvaluator.extractTicketCodeFromQrPayload(rawInput).trim()
        if (extracted.isBlank()) {
            return Result.failure(IllegalArgumentException("Código QR o folio vacío."))
        }

        val matchedLines = allTenantTickets.filter { t ->
            t.qrCodeHash.equals(extracted, ignoreCase = true) ||
                t.ticketFolioUuid.equals(extracted, ignoreCase = true) ||
                t.ticketFolioUuid.replace("-", "").startsWith(extracted.replace("-", ""), ignoreCase = true)
        }
        if (matchedLines.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Boleto '$extracted' no encontrado en la base de datos.")
            )
        }

        val first = matchedLines.first()
        val folioLines = allTenantTickets.filter { it.ticketFolioUuid == first.ticketFolioUuid }
        if (folioLines.all { it.isVoided }) {
            return Result.failure(
                IllegalStateException("Boleto anulado/eliminado: no es elegible para pago de premio.")
            )
        }
        val activeLines = folioLines.filter { !it.isVoided }
        val draw = draws.firstOrNull { it.id == first.drawId }
            ?: return Result.failure(IllegalStateException("El sorteo asociado al boleto no fue encontrado."))

        val ticketDateKey = SellerTicketsSearchEngine.dayKeyOf(first.createdAt, timeZone)
        val ticketDateDisplay = SellerTicketsSearchEngine.displayDateOf(first.createdAt, timeZone)
        val todayKey = SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, timeZone)

        val winningNumber = resolveWinningNumberForDrawOnDate(
            draw = draw,
            targetDateKey = ticketDateKey,
            dailyRegistry = dailyRegistry,
            finishedRecords = finishedRecords,
            todayKey = todayKey
        ) ?: activeLines
            .firstNotNullOfOrNull { it.declaredWinningNumber?.trim()?.takeIf { n -> n.isNotBlank() }?.padStart(2, '0') }
            ?: return Result.failure(
                IllegalStateException("El sorteo '${draw.name}' ($ticketDateDisplay) aún no tiene número ganador oficial declarado.")
            )

        val boothObj = booths.firstOrNull { it.id == first.boothId }
        val usersById = allUsers.associateBy { it.id }
        val group = buildWinningGroupIfWinner(
            folioUuid = first.ticketFolioUuid,
            lines = activeLines,
            draw = draw,
            winningNumber = winningNumber,
            booth = boothObj,
            currentBoothId = currentBooth?.id.orEmpty(),
            currentBoothCode = currentBooth?.boothCode.orEmpty().trim(),
            usersById = usersById,
            dateKey = ticketDateKey,
            dateDisplay = ticketDateDisplay
        ) ?: return Result.failure(
            IllegalStateException(
                "Boleto válido SIN premio. Sorteo ${draw.name} ($ticketDateDisplay) • Ganador oficial: Nº $winningNumber."
            )
        )

        return Result.success(group)
    }

    /**
     * Manual winner verification strictly by the SOLD NUMBER's unique ID printed on the physical
     * ticket (`NUM-XXXX-XXXX` or `TicketSaleEntity.id`).
     *
     * Explicitly REJECTS entering the ticket Folio ID (`#XXXXXXXX` / UUID) or QR code (`PR1-...`).
     */
    fun findWinningTicketBySoldNumberUniqueId(
        rawNumberIdInput: String,
        currentBooth: BoothEntity?,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<WinningTicketGroup> {
        val trimmed = rawNumberIdInput.trim()
        if (trimmed.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Ingrese el ID único del número ganador impreso en el boleto físico (ej: NUM-XXXX-XXXX).")
            )
        }

        // Explicitly block entering Ticket Folio ID or Ticket QR Code manually
        val looksLikeTicketId = TicketNumberIdCodec.looksLikeTicketQrCode(trimmed) ||
            trimmed.startsWith("#") ||
            allTenantTickets.any { t ->
                TicketNumberIdCodec.isTicketFolioOrQrCode(trimmed, t.ticketFolioUuid, t.qrCodeHash)
            }
        if (looksLikeTicketId) {
            return Result.failure(
                IllegalArgumentException(
                    "No ingrese el ID/Folio ni el código QR del boleto. Debe ingresar el ID único del NÚMERO ganador impreso en el boleto físico (ej: NUM-XXXX-XXXX)."
                )
            )
        }

        val matchedLine = allTenantTickets.firstOrNull { t ->
            TicketNumberIdCodec.matchesSoldNumberUniqueId(trimmed, t.id)
        } ?: return Result.failure(
            IllegalArgumentException(
                "ID único de número '$trimmed' no encontrado. Verifique el código impreso junto al número ganador en el boleto físico."
            )
        )

        val folioLines = allTenantTickets.filter { it.ticketFolioUuid == matchedLine.ticketFolioUuid }
        if (matchedLine.isVoided || folioLines.all { it.isVoided }) {
            return Result.failure(
                IllegalStateException("Boleto anulado/eliminado: este número no es elegible para pago de premio.")
            )
        }
        val activeLines = folioLines.filter { !it.isVoided }
        val draw = draws.firstOrNull { it.id == matchedLine.drawId }
            ?: return Result.failure(IllegalStateException("El sorteo asociado a este número no fue encontrado."))

        val ticketDateKey = SellerTicketsSearchEngine.dayKeyOf(matchedLine.createdAt, timeZone)
        val ticketDateDisplay = SellerTicketsSearchEngine.displayDateOf(matchedLine.createdAt, timeZone)
        val todayKey = SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, timeZone)

        val winningNumber = resolveWinningNumberForDrawOnDate(
            draw = draw,
            targetDateKey = ticketDateKey,
            dailyRegistry = dailyRegistry,
            finishedRecords = finishedRecords,
            todayKey = todayKey
        ) ?: activeLines
            .firstNotNullOfOrNull { it.declaredWinningNumber?.trim()?.takeIf { n -> n.isNotBlank() }?.padStart(2, '0') }
            ?: return Result.failure(
                IllegalStateException("El sorteo '${draw.name}' ($ticketDateDisplay) aún no tiene número ganador oficial declarado.")
            )

        val matchedNumberPadded = matchedLine.number.trim().padStart(2, '0')
        if (matchedNumberPadded != winningNumber) {
            return Result.failure(
                IllegalStateException(
                    "El ID ingresado corresponde al Nº $matchedNumberPadded (${draw.name}, $ticketDateDisplay), el cual NO es el número ganador oficial (Nº $winningNumber)."
                )
            )
        }

        val boothObj = booths.firstOrNull { it.id == matchedLine.boothId }
        val usersById = allUsers.associateBy { it.id }
        val group = buildWinningGroupIfWinner(
            folioUuid = matchedLine.ticketFolioUuid,
            lines = activeLines,
            draw = draw,
            winningNumber = winningNumber,
            booth = boothObj,
            currentBoothId = currentBooth?.id.orEmpty(),
            currentBoothCode = currentBooth?.boothCode.orEmpty().trim(),
            usersById = usersById,
            dateKey = ticketDateKey,
            dateDisplay = ticketDateDisplay
        ) ?: return Result.failure(
            IllegalStateException("No se pudo confirmar el premio para el número ingresado.")
        )

        return Result.success(group)
    }

    /**
     * QR-scan winner verification: decodes the ticket AND verifies that the scanned QR payload
     * contains the embedded unique ID of the winning number matching the database record.
     */
    fun findWinningTicketByQrPayload(
        rawQrPayload: String,
        currentBooth: BoothEntity?,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<QrWinnerLookupResult> {
        val groupResult = findWinningTicketByQrOrFolio(
            rawInput = rawQrPayload,
            currentBooth = currentBooth,
            draws = draws,
            booths = booths,
            allTenantTickets = allTenantTickets,
            allUsers = allUsers,
            dailyRegistry = dailyRegistry,
            finishedRecords = finishedRecords,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val group = groupResult.getOrElse { return Result.failure(it) }

        if (!TicketNumberIdCodec.hasEmbeddedNumberIds(rawQrPayload)) {
            return Result.failure(
                IllegalStateException(
                    "El código QR escaneado no contiene el ID único del número ganador. Escanee el QR oficial del boleto físico o ingrese manualmente el ID único del número ganador."
                )
            )
        }

        val verifiedWinningId = TicketNumberIdCodec.extractMatchingWinningNumberIdFromQr(
            rawQrPayload = rawQrPayload,
            winningNumber = group.winningNumber,
            winningLineIds = group.winningLineSaleIds
        ) ?: return Result.failure(
            IllegalStateException(
                "El ID del número ganador embebido en el código QR no coincide con el registro oficial de la venta."
            )
        )

        return Result.success(
            QrWinnerLookupResult(
                ticket = group,
                verifiedWinningNumberId = verifiedWinningId
            )
        )
    }

    /**
     * Unified verification entry point for physical ticket codes entered via handheld reader or keyboard:
     * - If [rawCode] is a full physical QR payload containing embedded sold-number IDs (`PR1-...|N:...`),
     *   validates it via [findWinningTicketByQrPayload] (`verifiedViaQr = true`).
     * - Otherwise validates it strictly as the winning number's unique ID via
     *   [findWinningTicketBySoldNumberUniqueId] (`verifiedViaQr = false`), rejecting plain Ticket Folio/QR IDs.
     */
    fun verifyPhysicalWinnerCode(
        rawCode: String,
        currentBooth: BoothEntity?,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<PhysicalWinnerVerificationResult> {
        val trimmed = rawCode.trim()
        if (trimmed.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Ingrese el código único del número ganador de la factura física o escanee el QR del boleto físico.")
            )
        }
        return if (TicketNumberIdCodec.hasEmbeddedNumberIds(trimmed)) {
            findWinningTicketByQrPayload(
                rawQrPayload = trimmed,
                currentBooth = currentBooth,
                draws = draws,
                booths = booths,
                allTenantTickets = allTenantTickets,
                allUsers = allUsers,
                dailyRegistry = dailyRegistry,
                finishedRecords = finishedRecords,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            ).map { qrRes ->
                PhysicalWinnerVerificationResult(
                    ticket = qrRes.ticket,
                    verifiedViaQr = true,
                    rawQrPayload = trimmed,
                    manualWinningNumberId = ""
                )
            }
        } else {
            findWinningTicketBySoldNumberUniqueId(
                rawNumberIdInput = trimmed,
                currentBooth = currentBooth,
                draws = draws,
                booths = booths,
                allTenantTickets = allTenantTickets,
                allUsers = allUsers,
                dailyRegistry = dailyRegistry,
                finishedRecords = finishedRecords,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            ).map { group ->
                PhysicalWinnerVerificationResult(
                    ticket = group,
                    verifiedViaQr = false,
                    rawQrPayload = "",
                    manualWinningNumberId = trimmed
                )
            }
        }
    }

    /**
     * Evaluates paid vs pending winning ticket prizes across a collection of valid tickets
     * for Finance, Cashier, and Executive P&L screens.
     */
    fun evaluateFinancePrizes(
        tickets: List<TicketSaleEntity>,
        draws: List<DrawEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): FinancePrizeEvaluation {
        val validTickets = tickets.filter { !it.isVoided }
        if (validTickets.isEmpty()) {
            return FinancePrizeEvaluation(0.0, 0, 0.0, 0, 0.0)
        }
        val drawsById = draws.associateBy { it.id }
        val todayKey = SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, timeZone)
        val winnerCache = mutableMapOf<Pair<String, String>, String?>()

        var paidTicketsCount = 0
        var paidPrizeTotal = 0.0
        var pendingTicketsCount = 0
        var pendingPrizeTotal = 0.0

        validTickets.groupBy { it.ticketFolioUuid }.values.forEach { folioLines ->
            val first = folioLines.first()
            val draw = drawsById[first.drawId]
            val dateKey = SellerTicketsSearchEngine.dayKeyOf(first.createdAt, timeZone)
            val cacheKey = first.drawId to dateKey
            val winNum = winnerCache.getOrPut(cacheKey) {
                resolveWinningNumberForDrawOnDate(
                    draw = draw,
                    targetDateKey = dateKey,
                    dailyRegistry = dailyRegistry,
                    finishedRecords = finishedRecords,
                    todayKey = todayKey
                )
            } ?: folioLines
                .firstNotNullOfOrNull { it.declaredWinningNumber?.trim()?.takeIf { n -> n.isNotBlank() }?.padStart(2, '0') }

            val isFolioPaid = folioLines.any { it.isPrizePaid || it.prizePayoutStatusEnum == PrizePayoutStatus.PAID }
            val persistedPaidSum = folioLines.sumOf { it.prizePaidAmount }
            val persistedPrizeSum = folioLines.sumOf { it.prizeAmount }
            val computedPrize = if (draw != null && winNum != null) {
                val mult = draw.payoutMultiplier.coerceAtLeast(1.0)
                folioLines
                    .filter { it.number.trim().padStart(2, '0') == winNum }
                    .sumOf { it.amount * mult }
            } else {
                0.0
            }

            val effectivePrize = when {
                isFolioPaid && persistedPaidSum > 0.0 -> persistedPaidSum
                persistedPrizeSum > 0.0 -> persistedPrizeSum
                computedPrize > 0.0 -> computedPrize
                else -> 0.0
            }

            if (effectivePrize > 0.0) {
                if (isFolioPaid) {
                    paidTicketsCount++
                    paidPrizeTotal += effectivePrize
                } else {
                    pendingTicketsCount++
                    pendingPrizeTotal += effectivePrize
                }
            }
        }

        return FinancePrizeEvaluation(
            declaredPrizeTotal = paidPrizeTotal + pendingPrizeTotal,
            paidTicketsCount = paidTicketsCount,
            paidPrizeTotal = paidPrizeTotal,
            pendingTicketsCount = pendingTicketsCount,
            pendingPrizeTotal = pendingPrizeTotal
        )
    }

    /**
     * Evaluates unpaid ("Pendiente de Pago") winning prizes per booth and computes how much
     * pending prize money the Administrator must still require from booths and deliver to Caja
     * together with their booth cash collection handover (`ADMIN_TO_CASHIER`).
     */
    fun evaluatePendingPrizesForHandover(
        booths: List<BoothEntity>,
        tickets: List<TicketSaleEntity>,
        draws: List<DrawEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        existingHandovers: List<CashHandoverEntity>,
        actorRole: UserRole,
        actorUserId: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): AdminPendingPrizeHandoverSummary {
        val scopedBooths = if (actorRole == UserRole.ADMINISTRATOR) {
            booths.filter { it.adminId == actorUserId }
        } else {
            booths
        }
        val scopedBoothIds = scopedBooths.map { it.id }.toSet()
        val validTickets = tickets.filter { t ->
            !t.isVoided && (actorRole != UserRole.ADMINISTRATOR || t.boothId in scopedBoothIds)
        }

        val overallEval = evaluateFinancePrizes(
            tickets = validTickets,
            draws = draws,
            dailyRegistry = dailyRegistry,
            finishedRecords = finishedRecords,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        val boothBreakdown = scopedBooths.mapNotNull { booth ->
            val boothTickets = validTickets.filter { t ->
                t.boothId == booth.id ||
                    (booth.boothCode.isNotBlank() && t.boothCode.equals(booth.boothCode, ignoreCase = true))
            }
            if (boothTickets.isEmpty()) return@mapNotNull null
            val bEval = evaluateFinancePrizes(
                tickets = boothTickets,
                draws = draws,
                dailyRegistry = dailyRegistry,
                finishedRecords = finishedRecords,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            if (bEval.pendingPrizeTotal <= 0.0 && bEval.paidPrizeTotal <= 0.0) return@mapNotNull null
            BoothPendingPrizeSummary(
                boothId = booth.id,
                boothCode = booth.displayBoothCode,
                boothName = booth.name,
                adminId = booth.adminId,
                pendingTicketsCount = bEval.pendingTicketsCount,
                pendingPrizeTotal = bEval.pendingPrizeTotal,
                paidTicketsCount = bEval.paidTicketsCount,
                paidPrizeTotal = bEval.paidPrizeTotal
            )
        }.sortedByDescending { it.pendingPrizeTotal }

        val relevantHandovers = existingHandovers.filter { h ->
            h.typeEnum == HandoverType.ADMIN_TO_CASHIER &&
                h.statusEnum != ApprovalStatus.REJECTED &&
                (actorRole != UserRole.ADMINISTRATOR || h.fromUserId == actorUserId)
        }
        val deliveredAmount = relevantHandovers.sumOf { it.pendingPrizesAmount.coerceAtLeast(0.0) }
        val deliveredTickets = relevantHandovers.sumOf { it.pendingPrizesTicketCount.coerceAtLeast(0) }
        val remainingToDeliver = (overallEval.pendingPrizeTotal - deliveredAmount).coerceAtLeast(0.0)

        return AdminPendingPrizeHandoverSummary(
            totalPendingTicketsCount = overallEval.pendingTicketsCount,
            totalPendingPrizeAmount = overallEval.pendingPrizeTotal,
            alreadyDeliveredToCajaAmount = deliveredAmount,
            alreadyDeliveredToCajaTickets = deliveredTickets,
            remainingPendingPrizesToDeliver = remainingToDeliver,
            totalPaidTicketsCount = overallEval.paidTicketsCount,
            totalPaidPrizeAmount = overallEval.paidPrizeTotal,
            boothBreakdown = boothBreakdown
        )
    }

    private fun buildWinningGroupIfWinner(
        folioUuid: String,
        lines: List<TicketSaleEntity>,
        draw: DrawEntity,
        winningNumber: String,
        booth: BoothEntity?,
        currentBoothId: String,
        currentBoothCode: String,
        usersById: Map<String, UserEntity>,
        dateKey: String,
        dateDisplay: String
    ): WinningTicketGroup? {
        val sortedLines = lines.sortedBy { it.createdAt }
        val winningLines = sortedLines.filter { it.number.trim().padStart(2, '0') == winningNumber }
        if (winningLines.isEmpty()) return null

        val first = sortedLines.first()
        val sellerUser = usersById[first.sellerId]
        val sellerRole = sellerUser?.roleEnum ?: UserRole.SELLER
        val sellerName = sellerUser?.fullName ?: "Usuario del Puesto"
        val safeMult = draw.payoutMultiplier.coerceAtLeast(1.0)
        val winningBetTotal = winningLines.sumOf { it.amount }
        val isPaid = winningLines.any { it.isPrizePaid || it.prizePayoutStatusEnum == PrizePayoutStatus.PAID }
        val effectiveStatus = when {
            isPaid -> PrizePayoutStatus.PAID
            winningLines.all { it.prizePayoutStatusEnum == PrizePayoutStatus.PENDING_PAYOUT } -> PrizePayoutStatus.PENDING_PAYOUT
            winningLines.any { it.prizePayoutStatusEnum == PrizePayoutStatus.PENDING_PAYOUT } -> PrizePayoutStatus.PENDING_PAYOUT
            else -> winningLines.first().prizePayoutStatusEnum
        }
        val persistedPaidSum = sortedLines.sumOf { it.prizePaidAmount }
        val persistedPrizeSum = winningLines.sumOf { it.prizeAmount }
        val prizeAmount = when {
            isPaid && persistedPaidSum > 0.0 -> persistedPaidSum
            persistedPrizeSum > 0.0 -> persistedPrizeSum
            else -> winningBetTotal * safeMult
        }

        val matchesCurrentBooth = currentBoothId.isNotBlank() && (
            first.boothId == currentBoothId ||
                (currentBoothCode.isNotBlank() && first.boothCode.equals(currentBoothCode, ignoreCase = true))
            )

        val paidLineMeta = sortedLines.firstOrNull { it.prizePaidByName.isNotBlank() || it.prizePaidNote.isNotBlank() || it.prizePaidAt != null } ?: first
        val paidByRoleEnum = UserRole.entries.firstOrNull { it.name == paidLineMeta.prizePaidByRole }
        val reclaimedMeta = sortedLines.firstOrNull {
            it.isPrizeReclaimedByAdmin || it.prizeReclaimedStatus.isNotBlank() || it.prizeReclaimedInvoiceFolio.isNotBlank()
        }
        val isReclaimed = sortedLines.any { it.isPrizeReclaimedByAdmin }
        return WinningTicketGroup(
            folioUuid = folioUuid,
            shortTicketId = SellerTicketsSearchEngine.formatShortTicketId(folioUuid),
            qrCodeHash = first.qrCodeHash,
            boothId = first.boothId,
            boothCode = first.boothCode.ifBlank { booth?.displayBoothCode.orEmpty() },
            boothName = first.boothName.ifBlank { booth?.name ?: "Puesto" },
            raffleName = booth?.raffleName.orEmpty(),
            drawId = draw.id,
            drawName = draw.name,
            drawColorHex = draw.colorHex,
            drawCutoffTime = draw.cutoffTime,
            drawDateKey = dateKey,
            drawDateDisplay = dateDisplay,
            payoutMultiplier = safeMult,
            winningNumber = winningNumber,
            sellerId = first.sellerId,
            sellerName = sellerName,
            sellerRole = sellerRole,
            sellerRoleLabel = sellerRole.labelEs,
            customerCode = first.customerCode,
            customerNameEnc = first.customerNameEnc,
            paymentMethod = first.paymentEnum,
            currency = first.currencyEnum,
            allItems = sortedLines.map { CartLineItem(number = it.number, amount = it.amount) },
            winningItems = winningLines.map { CartLineItem(number = it.number, amount = it.amount) },
            ticketTotalBet = if (first.isLoyaltyFreeTicket) 0.0 else sortedLines.sumOf { it.amount },
            winningBetAmount = winningBetTotal,
            prizeAmount = prizeAmount,
            isPrizePaid = isPaid,
            prizePaidAt = paidLineMeta.prizePaidAt,
            prizePaidByName = paidLineMeta.prizePaidByName,
            prizePaidByRole = paidByRoleEnum,
            prizePaidNote = paidLineMeta.prizePaidNote,
            createdAt = first.createdAt,
            belongsToCurrentBooth = matchesCurrentBooth,
            winningLineSaleIds = winningLines.map { it.id },
            prizePayoutStatus = effectiveStatus,
            isPrizeReclaimedByAdmin = isReclaimed,
            prizeReclaimedStatus = reclaimedMeta?.prizeReclaimedStatus.orEmpty(),
            prizeReclaimedByAdminName = reclaimedMeta?.prizeReclaimedByAdminName.orEmpty(),
            prizeReclaimedInvoiceFolio = reclaimedMeta?.prizeReclaimedInvoiceFolio.orEmpty(),
            prizeReclaimedAt = reclaimedMeta?.prizeReclaimedAt
        )
    }
}
