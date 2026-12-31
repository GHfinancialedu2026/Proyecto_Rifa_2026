package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class RotatorActivityType(val labelEs: String) {
    SALE("Venta de Números"),
    PRIZE_PAYOUT("Pago de Premio"),
    TICKET_VOID("Eliminación de Boleto")
}

data class RotatorDrawSaleSummary(
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val ticketCount: Int,
    val playCount: Int,
    val totalSold: Double
)

data class RotatorPaidWinningTicketDetail(
    val folioUuid: String,
    val shortFolio: String,
    val drawId: String,
    val drawName: String,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val winningNumber: String,
    val numbersSummary: String,
    val betAmount: Double,
    val prizePaidAmount: Double,
    val paidAt: Long,
    val paidNote: String,
    val originalSellerName: String
)

data class RotatorActivityLogEntry(
    val id: String,
    val timestamp: Long,
    val type: RotatorActivityType,
    val drawName: String,
    val folioShort: String,
    val summary: String,
    val amount: Double,
    val detailNote: String = ""
)

data class RotatorHistoricalShiftRow(
    val dateKey: String,
    val displayDate: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val rotatorId: String,
    val rotatorName: String,
    val ticketCount: Int,
    val playCount: Int,
    val totalSold: Double,
    val prizesPaidCount: Int,
    val prizesPaidAmount: Double
)

data class RotatorDailyCandidate(
    val rotatorId: String,
    val rotatorName: String,
    val totalSales: Double,
    val totalPrizesPaid: Double,
    val actionsCount: Int
)

data class RotatorDailyHandoverReport(
    val dateKey: String,
    val displayDate: String,
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val titularSellerName: String,
    val rotatorId: String,
    val rotatorName: String,
    val salesByDraw: List<RotatorDrawSaleSummary>,
    val totalSales: Double,
    val totalSoldTicketsCount: Int,
    val paidWinningTickets: List<RotatorPaidWinningTicketDetail>,
    val totalPrizesPaid: Double,
    val netDeliverable: Double,
    val activityLog: List<RotatorActivityLogEntry>,
    val voidedTicketsCount: Int,
    val voidedTicketsAmount: Double
) {
    val hasAnyMovement: Boolean
        get() = salesByDraw.isNotEmpty() || paidWinningTickets.isNotEmpty() || activityLog.isNotEmpty()
}

data class PrintableDailyHandoverDocument(
    val title: String,
    val subtitle: String,
    val lines: List<String>,
    val footer: String
)

/**
 * Pure deterministic engine for per-day Rotator movement auditing and daily cash handover reports.
 *
 * Strictly scoped to a SINGLE calendar day ([targetDateKey], yyyy-MM-dd):
 * - Computes sales grouped by draw made by the Rotator in the assigned booth.
 * - Computes every winning ticket PAID by that Rotator on that day (using [TicketSaleEntity.prizePaidByUserId]
 *   and [WinningNumberSaleEntity.paidByUserId]) and deducts them from total sales:
 *   `netDeliverable = totalSales - totalPrizesPaid`.
 * - Aggregates a complete chronological audit timeline of all Rotator actions:
 *   number sales, prize payouts, and ticket voids/deletions.
 * - Builds an internal historical registry of all dates and draws worked by Rotators in the booth.
 */
object RotatorMovementReportEngine {

    fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun displayDateKey(dateKey: String): String {
        val parts = dateKey.trim().split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dateKey
    }

    fun formatTimeOfDay(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    /**
     * Resolves all user IDs recognized as Rotators for [booth] (users with [UserRole.ROTATOR]
     * plus any rotatorId referenced in [assignments] for that booth).
     */
    fun resolveKnownRotatorIds(
        booth: BoothEntity,
        users: List<UserEntity>,
        assignments: List<RotatorBoothAssignmentEntity>
    ): Set<String> {
        val fromRoles = users.filter { it.roleEnum == UserRole.ROTATOR }.map { it.id }
        val fromAssignments = assignments.filter { it.boothId == booth.id }.map { it.rotatorId }
        return (fromRoles + fromAssignments)
            .filter { it.isNotBlank() && it != booth.assignedSellerId }
            .toSet()
    }

    /**
     * Lists all Rotators who recorded ANY movement (sales, prize payout, or ticket deletion)
     * in [booth] on the single calendar day [targetDateKey].
     */
    fun listRotatorsWithMovementOnDay(
        booth: BoothEntity,
        targetDateKey: String,
        tickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        deletedTicketReports: List<DeletedTicketReportEntity>,
        users: List<UserEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<RotatorDailyCandidate> {
        val rotatorIds = resolveKnownRotatorIds(booth, users, assignments)
        val usersById = users.associateBy { it.id }

        val salesByRotator = tickets
            .filter { t ->
                t.boothId == booth.id &&
                    !t.isVoided &&
                    !t.isPosDraft &&
                    t.sellerId in rotatorIds &&
                    dayKeyOf(t.createdAt, timeZone) == targetDateKey
            }
            .groupBy { it.sellerId }

        val paidTicketsByRotator = tickets
            .filter { t ->
                t.boothId == booth.id &&
                    !t.isVoided &&
                    !t.isPosDraft &&
                    (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                    t.prizePaidByUserId in rotatorIds &&
                    dayKeyOf(t.prizePaidAt ?: t.createdAt, timeZone) == targetDateKey
            }
            .groupBy { it.prizePaidByUserId }

        val paidWinSalesByRotator = winningNumberSales
            .filter { w ->
                w.boothId == booth.id &&
                    w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                    w.paidByUserId in rotatorIds &&
                    dayKeyOf(w.paidAt ?: w.saleCreatedAt, timeZone) == targetDateKey
            }
            .groupBy { w -> w.paidByUserId }

        val voidsByRotator = deletedTicketReports
            .filter { d ->
                d.boothId == booth.id &&
                    d.deletedByUserId in rotatorIds &&
                    dayKeyOf(d.deletedAt, timeZone) == targetDateKey
            }
            .groupBy { it.deletedByUserId }

        // Also include rotators actively assigned to this booth on targetDateKey so empty-day preview works
        val assignedOnDayIds = assignments
            .filter { a ->
                a.boothId == booth.id &&
                    a.isActiveStatus &&
                    targetDateKey >= a.startDateKey &&
                    targetDateKey <= a.endDateKey
            }
            .map { it.rotatorId }

        val candidateIds = (
            salesByRotator.keys +
                paidTicketsByRotator.keys +
                paidWinSalesByRotator.keys +
                voidsByRotator.keys +
                assignedOnDayIds
            ).filter { it.isNotBlank() }.distinct()

        return candidateIds.map { rId ->
            val rotSales = salesByRotator[rId].orEmpty()
            val rotPaidTickets = paidTicketsByRotator[rId].orEmpty()
            val coveredFolios = rotPaidTickets.map { it.ticketFolioUuid }.toSet()
            val extraWinSales = paidWinSalesByRotator[rId].orEmpty()
                .filter { it.ticketFolioUuid !in coveredFolios }
            val rotVoids = voidsByRotator[rId].orEmpty()

            val totalSales = rotSales.sumOf { it.amount }
            val totalPaid = rotPaidTickets.sumOf { it.prizePaidAmount } +
                extraWinSales.sumOf { it.prizeAmount }
            val resolvedName = usersById[rId]?.fullName
                ?: assignments.firstOrNull { it.rotatorId == rId }?.rotatorName
                ?: rotPaidTickets.firstOrNull { it.prizePaidByName.isNotBlank() }?.prizePaidByName
                ?: rotVoids.firstOrNull { it.deletedByName.isNotBlank() }?.deletedByName
                ?: "Rotador"

            val actionsCount = rotSales.map { it.ticketFolioUuid }.distinct().size +
                (rotPaidTickets.map { it.ticketFolioUuid }.distinct().size + extraWinSales.map { it.ticketFolioUuid }.distinct().size) +
                rotVoids.size

            RotatorDailyCandidate(
                rotatorId = rId,
                rotatorName = resolvedName,
                totalSales = totalSales,
                totalPrizesPaid = totalPaid,
                actionsCount = actionsCount
            )
        }.sortedWith(
            compareByDescending<RotatorDailyCandidate> { it.totalSales + it.totalPrizesPaid }
                .thenBy { it.rotatorName.lowercase(Locale.US) }
        )
    }

    /**
     * Builds the strict SINGLE-DAY handover report for [booth] and [targetRotatorId] on [targetDateKey].
     * If [targetRotatorId] is null, combines movement for the primary/all rotators who operated on that day.
     */
    fun buildDailyHandoverReport(
        booth: BoothEntity,
        targetDateKey: String,
        targetRotatorId: String?,
        tickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        deletedTicketReports: List<DeletedTicketReportEntity>,
        draws: List<DrawEntity>,
        users: List<UserEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorDailyHandoverReport {
        val usersById = users.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }
        val knownRotatorIds = resolveKnownRotatorIds(booth, users, assignments)

        val scopedRotatorIds: Set<String> = if (!targetRotatorId.isNullOrBlank()) {
            setOf(targetRotatorId)
        } else {
            knownRotatorIds
        }

        val titularSellerName = booth.assignedSellerId?.let { usersById[it]?.fullName } ?: "Sin titular"
        val resolvedRotatorId = targetRotatorId?.takeIf { it.isNotBlank() } ?: "ALL_ROTATORS"
        val resolvedRotatorName = when {
            !targetRotatorId.isNullOrBlank() -> usersById[targetRotatorId]?.fullName
                ?: assignments.firstOrNull { it.rotatorId == targetRotatorId }?.rotatorName
                ?: "Rotador"
            else -> "Todos los Rotadores"
        }

        // 1. Sales made by the rotator on this booth & day
        val daySalesRows = tickets.filter { t ->
            t.boothId == booth.id &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.sellerId in scopedRotatorIds &&
                dayKeyOf(t.createdAt, timeZone) == targetDateKey
        }

        val salesByDraw = daySalesRows
            .groupBy { it.drawId }
            .map { (drawId, rows) ->
                val draw = drawsById[drawId]
                val drawName = draw?.name ?: "Sorteo"
                RotatorDrawSaleSummary(
                    drawId = drawId,
                    drawName = drawName,
                    drawColorHex = draw?.colorHex ?: 0xFF1565C0,
                    cutoffTime = draw?.cutoffTime ?: "",
                    ticketCount = rows.map { it.ticketFolioUuid }.distinct().size,
                    playCount = rows.size,
                    totalSold = rows.sumOf { it.amount }
                )
            }
            .sortedWith(compareBy<RotatorDrawSaleSummary> { it.cutoffTime }.thenBy { it.drawName })

        val totalSales = salesByDraw.sumOf { it.totalSold }
        val totalSoldTicketsCount = daySalesRows.map { it.ticketFolioUuid }.distinct().size

        // 2. Winning tickets PAID by this rotator on this day (deducted from daily handover)
        val paidTicketRows = tickets.filter { t ->
            t.boothId == booth.id &&
                !t.isVoided &&
                !t.isPosDraft &&
                (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                t.prizePaidByUserId in scopedRotatorIds &&
                dayKeyOf(t.prizePaidAt ?: t.createdAt, timeZone) == targetDateKey
        }

        val allTicketsByFolio = tickets.filter { it.boothId == booth.id }.groupBy { it.ticketFolioUuid }

        val paidFromTickets = paidTicketRows
            .groupBy { it.ticketFolioUuid }
            .map { (folioUuid, rows) ->
                val first = rows.first()
                val fullFolioRows = allTicketsByFolio[folioUuid].orEmpty().ifEmpty { rows }
                val draw = drawsById[first.drawId]
                val drawDateKey = dayKeyOf(first.createdAt, timeZone)
                val winningNums = rows.map { it.number }.distinct().joinToString(", ")
                val numbersSummary = fullFolioRows.joinToString(", ") {
                    "${it.number}(C$${"%.0f".format(Locale.US, it.amount)})"
                }
                val originalSellerName = usersById[first.sellerId]?.fullName ?: "Vendedor"
                RotatorPaidWinningTicketDetail(
                    folioUuid = folioUuid,
                    shortFolio = folioUuid.take(8).uppercase(Locale.US),
                    drawId = first.drawId,
                    drawName = draw?.name ?: "Sorteo",
                    drawDateKey = drawDateKey,
                    drawDateDisplay = displayDateKey(drawDateKey),
                    winningNumber = winningNums,
                    numbersSummary = numbersSummary,
                    betAmount = rows.sumOf { it.amount },
                    prizePaidAmount = rows.sumOf { it.prizePaidAmount },
                    paidAt = rows.maxOfOrNull { it.prizePaidAt ?: it.createdAt } ?: first.createdAt,
                    paidNote = rows.firstOrNull { it.prizePaidNote.isNotBlank() }?.prizePaidNote.orEmpty(),
                    originalSellerName = originalSellerName
                )
            }

        val paidFolioIds = paidFromTickets.map { it.folioUuid }.toSet()

        val paidFromWinRegistry = winningNumberSales
            .filter { w ->
                w.boothId == booth.id &&
                    w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                    w.paidByUserId in scopedRotatorIds &&
                    w.ticketFolioUuid !in paidFolioIds &&
                    dayKeyOf(w.paidAt ?: w.saleCreatedAt, timeZone) == targetDateKey
            }
            .groupBy { it.ticketFolioUuid }
            .map { (folioUuid, rows) ->
                val first = rows.first()
                val draw = drawsById[first.drawId]
                RotatorPaidWinningTicketDetail(
                    folioUuid = folioUuid,
                    shortFolio = folioUuid.take(8).uppercase(Locale.US),
                    drawId = first.drawId,
                    drawName = draw?.name ?: first.drawName,
                    drawDateKey = first.drawDateKey,
                    drawDateDisplay = displayDateKey(first.drawDateKey),
                    winningNumber = rows.map { it.winningNumber }.distinct().joinToString(", "),
                    numbersSummary = rows.joinToString(", ") {
                        "${it.winningNumber}(C$${"%.0f".format(Locale.US, it.betAmount)})"
                    },
                    betAmount = rows.sumOf { it.betAmount },
                    prizePaidAmount = rows.sumOf { it.prizeAmount },
                    paidAt = rows.maxOfOrNull { it.paidAt ?: it.saleCreatedAt } ?: first.saleCreatedAt,
                    paidNote = rows.firstOrNull { it.paidNote.isNotBlank() }?.paidNote.orEmpty(),
                    originalSellerName = first.sellerName.ifBlank { usersById[first.sellerId]?.fullName ?: "Vendedor" }
                )
            }

        val paidWinningTickets = (paidFromTickets + paidFromWinRegistry)
            .sortedByDescending { it.paidAt }

        val totalPrizesPaid = paidWinningTickets.sumOf { it.prizePaidAmount }
        val netDeliverable = totalSales - totalPrizesPaid

        // 3. Tickets voided / deleted by this rotator on this booth & day
        val dayVoidReports = deletedTicketReports.filter { d ->
            d.boothId == booth.id &&
                d.deletedByUserId in scopedRotatorIds &&
                dayKeyOf(d.deletedAt, timeZone) == targetDateKey
        }
        val voidedTicketsCount = dayVoidReports.size
        val voidedTicketsAmount = dayVoidReports.sumOf { it.totalAmount }

        // 4. Complete chronological action log (Sales + Prize Payouts + Ticket Deletions)
        val activityEntries = mutableListOf<RotatorActivityLogEntry>()

        // 4a. Sales actions grouped by folio
        daySalesRows.groupBy { it.ticketFolioUuid }.forEach { (folioUuid, rows) ->
            val first = rows.first()
            val drawName = drawsById[first.drawId]?.name ?: "Sorteo"
            val numsSummary = rows.joinToString(", ") {
                "${it.number}(C$${"%.0f".format(Locale.US, it.amount)})"
            }
            val actorName = usersById[first.sellerId]?.fullName ?: resolvedRotatorName
            activityEntries.add(
                RotatorActivityLogEntry(
                    id = "SALE_$folioUuid",
                    timestamp = rows.maxOfOrNull { it.createdAt } ?: first.createdAt,
                    type = RotatorActivityType.SALE,
                    drawName = drawName,
                    folioShort = folioUuid.take(8).uppercase(Locale.US),
                    summary = "Números: $numsSummary",
                    amount = rows.sumOf { it.amount },
                    detailNote = "Vendido por $actorName (${first.paymentEnum.labelEs})"
                )
            )
        }

        // 4b. Prize payout actions
        paidWinningTickets.forEach { paid ->
            activityEntries.add(
                RotatorActivityLogEntry(
                    id = "PAY_${paid.folioUuid}",
                    timestamp = paid.paidAt,
                    type = RotatorActivityType.PRIZE_PAYOUT,
                    drawName = paid.drawName,
                    folioShort = paid.shortFolio,
                    summary = "Nº Ganador ${paid.winningNumber} • Apostado ${formatNetCordobas(paid.betAmount)}",
                    amount = paid.prizePaidAmount,
                    detailNote = buildString {
                        append("Boleto del ${paid.drawDateDisplay}")
                        if (paid.paidNote.isNotBlank()) append(" • ${paid.paidNote}")
                    }
                )
            )
        }

        // 4c. Ticket deletion / void actions
        dayVoidReports.forEach { voidRep ->
            activityEntries.add(
                RotatorActivityLogEntry(
                    id = "VOID_${voidRep.id}",
                    timestamp = voidRep.deletedAt,
                    type = RotatorActivityType.TICKET_VOID,
                    drawName = voidRep.drawName,
                    folioShort = voidRep.ticketFolioUuid.take(8).uppercase(Locale.US),
                    summary = "Eliminado: ${voidRep.numbersSummary}",
                    amount = voidRep.totalAmount,
                    detailNote = voidRep.reason.ifBlank { "Anulación de boleto por rotador" }
                )
            )
        }

        return RotatorDailyHandoverReport(
            dateKey = targetDateKey,
            displayDate = displayDateKey(targetDateKey),
            boothId = booth.id,
            boothName = booth.name,
            boothCode = booth.displayBoothCode,
            titularSellerName = titularSellerName,
            rotatorId = resolvedRotatorId,
            rotatorName = resolvedRotatorName,
            salesByDraw = salesByDraw,
            totalSales = totalSales,
            totalSoldTicketsCount = totalSoldTicketsCount,
            paidWinningTickets = paidWinningTickets,
            totalPrizesPaid = totalPrizesPaid,
            netDeliverable = netDeliverable,
            activityLog = activityEntries.sortedByDescending { it.timestamp },
            voidedTicketsCount = voidedTicketsCount,
            voidedTicketsAmount = voidedTicketsAmount
        )
    }

    /**
     * Builds the internal historical registry for [booth] listing every (date, draw, rotator) shift
     * where a Rotator recorded sales or paid prizes in this booth, newest date first.
     */
    fun buildBoothRotatorHistoricalRegistry(
        booth: BoothEntity,
        tickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        draws: List<DrawEntity>,
        users: List<UserEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<RotatorHistoricalShiftRow> {
        val rotatorIds = resolveKnownRotatorIds(booth, users, assignments)
        val usersById = users.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }

        data class ShiftKey(val dateKey: String, val drawId: String, val rotatorId: String)

        val salesGrouped = tickets
            .filter { t ->
                t.boothId == booth.id &&
                    !t.isVoided &&
                    !t.isPosDraft &&
                    t.sellerId in rotatorIds
            }
            .groupBy { t -> ShiftKey(dayKeyOf(t.createdAt, timeZone), t.drawId, t.sellerId) }

        val paidTicketGrouped = tickets
            .filter { t ->
                t.boothId == booth.id &&
                    !t.isVoided &&
                    !t.isPosDraft &&
                    (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                    t.prizePaidByUserId in rotatorIds
            }
            .groupBy { t -> ShiftKey(dayKeyOf(t.prizePaidAt ?: t.createdAt, timeZone), t.drawId, t.prizePaidByUserId) }

        val allKeys = (salesGrouped.keys + paidTicketGrouped.keys).toMutableSet()

        // Also capture paid entries from winningNumberSales not already in tickets
        val paidWinGrouped = winningNumberSales
            .filter { w ->
                w.boothId == booth.id &&
                    w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                    w.paidByUserId in rotatorIds
            }
            .groupBy { w -> ShiftKey(dayKeyOf(w.paidAt ?: w.saleCreatedAt, timeZone), w.drawId, w.paidByUserId) }
        allKeys.addAll(paidWinGrouped.keys)

        return allKeys.map { key ->
            val salesRows = salesGrouped[key].orEmpty()
            val paidRows = paidTicketGrouped[key].orEmpty()
            val coveredFolios = paidRows.map { it.ticketFolioUuid }.toSet()
            val extraPaidWin = paidWinGrouped[key].orEmpty().filter { it.ticketFolioUuid !in coveredFolios }

            val draw = drawsById[key.drawId]
            val drawName = draw?.name
                ?: extraPaidWin.firstOrNull()?.drawName
                ?: "Sorteo"
            val rotatorName = usersById[key.rotatorId]?.fullName
                ?: assignments.firstOrNull { it.rotatorId == key.rotatorId }?.rotatorName
                ?: "Rotador"

            RotatorHistoricalShiftRow(
                dateKey = key.dateKey,
                displayDate = displayDateKey(key.dateKey),
                drawId = key.drawId,
                drawName = drawName,
                drawColorHex = draw?.colorHex ?: 0xFF1565C0,
                rotatorId = key.rotatorId,
                rotatorName = rotatorName,
                ticketCount = salesRows.map { it.ticketFolioUuid }.distinct().size,
                playCount = salesRows.size,
                totalSold = salesRows.sumOf { it.amount },
                prizesPaidCount = paidRows.map { it.ticketFolioUuid }.distinct().size + extraPaidWin.map { it.ticketFolioUuid }.distinct().size,
                prizesPaidAmount = paidRows.sumOf { it.prizePaidAmount } + extraPaidWin.sumOf { it.prizeAmount }
            )
        }.sortedWith(
            compareByDescending<RotatorHistoricalShiftRow> { it.dateKey }
                .thenBy { it.drawName.lowercase(Locale.US) }
        )
    }

    /**
     * Formats the strict per-day handover report into printable lines for thermal printers (58/76/80mm)
     * and Android System Print / PDF export.
     */
    fun formatPrintableDailyHandoverReport(
        report: RotatorDailyHandoverReport,
        brandName: String,
        requestedByLabel: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): PrintableDailyHandoverDocument {
        val lines = mutableListOf<String>()
        lines.add("REPORTE DIARIO DE ENTREGA - ROTADOR")
        lines.add("Puesto: ${report.boothName} (${report.boothCode})")
        lines.add("Titular: ${report.titularSellerName}")
        lines.add("Rotador: ${report.rotatorName}")
        lines.add("Fecha (Solo Dia): ${report.displayDate}")
        lines.add("Solicitado por: $requestedByLabel")
        lines.add("--------------------------------")
        lines.add("1. VENTA POR SORTEO")
        if (report.salesByDraw.isEmpty()) {
            lines.add("   Sin ventas registradas en este dia.")
        } else {
            report.salesByDraw.forEach { d ->
                lines.add("   ${d.drawName} (${d.ticketCount} bol): ${formatNetCordobas(d.totalSold)}")
            }
        }
        lines.add("   TOTAL VENTA ROTADOR: ${formatNetCordobas(report.totalSales)}")
        lines.add("--------------------------------")
        lines.add("2. PREMIOS PAGADOS POR ROTADOR")
        if (report.paidWinningTickets.isEmpty()) {
            lines.add("   Sin premios pagados en este dia.")
        } else {
            report.paidWinningTickets.forEach { p ->
                val hora = formatTimeOfDay(p.paidAt, timeZone)
                lines.add("   #${p.shortFolio} ${p.drawName} N°${p.winningNumber} ($hora): -${formatNetCordobas(p.prizePaidAmount)}")
            }
        }
        lines.add("   TOTAL PREMIOS PAGADOS (${report.paidWinningTickets.size}): -${formatNetCordobas(report.totalPrizesPaid)}")
        lines.add("--------------------------------")
        lines.add("3. LIQUIDACION DE ENTREGA DEL DIA")
        lines.add("   (+) Total Vendido:     ${formatNetCordobas(report.totalSales)}")
        lines.add("   (-) Premios Pagados:  -${formatNetCordobas(report.totalPrizesPaid)}")
        val netLabel = if (report.netDeliverable >= 0.0) {
            "   (=) NETO A ENTREGAR:   ${formatNetCordobas(report.netDeliverable)}"
        } else {
            "   (=) SALDO A FAVOR ROT: ${formatNetCordobas(kotlin.math.abs(report.netDeliverable))}"
        }
        lines.add(netLabel)
        lines.add("--------------------------------")
        lines.add("4. AUDITORIA DE ACCIONES DEL DIA")
        lines.add("   Ventas realizadas:   ${report.totalSoldTicketsCount} boletos")
        lines.add("   Premios pagados:     ${report.paidWinningTickets.size} boletos")
        lines.add("   Boletos eliminados:  ${report.voidedTicketsCount} (${formatNetCordobas(report.voidedTicketsAmount)})")
        lines.add("--------------------------------")
        lines.add("Firma Rotador: _____________________")
        lines.add("Recibe (Titular/Admin): ____________")

        return PrintableDailyHandoverDocument(
            title = "${brandName.ifBlank { "Proyecto Rifa" }} - Entrega Rotador",
            subtitle = "${report.boothName} • ${report.displayDate} • ${report.rotatorName}",
            lines = lines,
            footer = "Reporte diario oficial (solo por día). Deducción automática de premios pagados por el rotador."
        )
    }
}
