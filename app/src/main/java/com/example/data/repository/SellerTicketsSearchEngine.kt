package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class SellerTicketsTabMode(val labelEs: String) {
    SOLD("Boletos Vendidos"),
    DELETED("Boletos Eliminados")
}

/**
 * Represents a user (Seller or Rotator) who sold one or more tickets
 * in the searched booth, date, and draw.
 */
data class TicketSellerContributor(
    val userId: String,
    val fullName: String,
    val role: UserRole,
    val roleLabel: String,
    val soldTicketCount: Int,
    val deletedTicketCount: Int
)

/**
 * Grouped ticket (by folio UUID) sold at the booth for a given date & draw.
 */
data class BoothTicketGroup(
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
    val drawDateKey: String,
    val sellerId: String,
    val sellerName: String,
    val sellerRole: UserRole,
    val sellerRoleLabel: String,
    val customerCode: String,
    val customerNameEnc: String,
    val paymentMethod: PaymentMethod,
    val currency: CurrencyCode,
    val items: List<CartLineItem>,
    val numbersCount: Int,
    val totalPaid: Double,
    val isLoyaltyFreeTicket: Boolean,
    val isVoided: Boolean,
    val reprintCount: Int,
    val isPrizePaid: Boolean,
    val prizePayoutStatus: PrizePayoutStatus = PrizePayoutStatus.NONE,
    val prizeAmount: Double = 0.0,
    val royaltyCode: String,
    val physicalPrinted: Boolean,
    val createdAt: Long,
    val canDelete: Boolean,
    val deletionReport: DeletedTicketReportEntity?
)

/**
 * Full search result for a Booth (matched by unique Booth ID), Date, and Draw.
 * Includes tickets sold by both Sellers and Rotators who operated that booth.
 */
data class SellerTicketsSearchResult(
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val draw: DrawEntity?,
    val dateKey: String,
    val dateDisplay: String,
    val isDrawFinished: Boolean,
    val drawStatusLabel: String,
    val contributors: List<TicketSellerContributor>,
    val soldTickets: List<BoothTicketGroup>,
    val deletedTickets: List<BoothTicketGroup>,
    val soldTicketsCount: Int,
    val deletedTicketsCount: Int,
    val totalSoldAmount: Double,
    val totalDeletedAmount: Double,
    val hasResults: Boolean
)

object SellerTicketsSearchEngine {

    private val dayKeyFormatter = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    private val displayDateFormatter = ThreadLocal.withInitial { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    private val displayTimeFormatter = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = dayKeyFormatter.get()!!
        if (fmt.timeZone.id != timeZone.id) fmt.timeZone = timeZone
        return fmt.format(Date(epochMillis))
    }

    fun displayDateOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = displayDateFormatter.get()!!
        if (fmt.timeZone.id != timeZone.id) fmt.timeZone = timeZone
        return fmt.format(Date(epochMillis))
    }

    fun displayTimeOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = displayTimeFormatter.get()!!
        if (fmt.timeZone.id != timeZone.id) fmt.timeZone = timeZone
        return fmt.format(Date(epochMillis))
    }

    fun formatShortTicketId(folioUuid: String): String {
        val clean = folioUuid.replace("-", "").trim()
        return if (clean.length >= 8) clean.take(8).uppercase(Locale.US) else clean.uppercase(Locale.US)
    }

    /**
     * Returns true when the draw for [targetDateKey] has already finished (closed, auto-blocked,
     * winning number declared, past cutoff on today, or a previous calendar date).
     */
    fun isDrawFinishedForDate(
        draw: DrawEntity?,
        targetDateKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (draw == null) return true
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        return when {
            targetDateKey < todayKey -> true
            targetDateKey > todayKey -> false
            else -> draw.isClosed ||
                draw.isAutoBlocked ||
                draw.winningNumber != null ||
                !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)
        }
    }

    /**
     * Searches all tickets matching [booth] (by unique booth ID / boothCode), [selectedDateMillis]
     * (calendar day), and [drawId], regardless of whether sold by a Seller or a Rotator.
     */
    fun searchBoothTicketsByDateAndDraw(
        booth: BoothEntity?,
        selectedDateMillis: Long,
        drawId: String,
        draws: List<DrawEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        deletedReports: List<DeletedTicketReportEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): SellerTicketsSearchResult {
        val targetDateKey = dayKeyOf(selectedDateMillis, timeZone)
        val targetDateDisplay = displayDateOf(selectedDateMillis, timeZone)
        val draw = draws.firstOrNull { it.id == drawId }
        val isFinished = isDrawFinishedForDate(draw, targetDateKey, serverNowMillis, timeZone)
        val statusLabel = when {
            draw == null -> "SIN SORTEO"
            draw.winningNumber != null && targetDateKey == dayKeyOf(serverNowMillis, timeZone) ->
                "FINALIZADO • GANADOR #${draw.winningNumber}"
            isFinished -> "FINALIZADO"
            else -> "ACTIVO • CIERRE ${draw.cutoffTime}"
        }

        if (booth == null || draw == null) {
            return SellerTicketsSearchResult(
                boothId = booth?.id.orEmpty(),
                boothCode = booth?.displayBoothCode.orEmpty(),
                boothName = booth?.name.orEmpty(),
                draw = draw,
                dateKey = targetDateKey,
                dateDisplay = targetDateDisplay,
                isDrawFinished = isFinished,
                drawStatusLabel = statusLabel,
                contributors = emptyList(),
                soldTickets = emptyList(),
                deletedTickets = emptyList(),
                soldTicketsCount = 0,
                deletedTicketsCount = 0,
                totalSoldAmount = 0.0,
                totalDeletedAmount = 0.0,
                hasResults = false
            )
        }

        val usersById = allUsers.associateBy { it.id }
        val targetBoothCode = booth.boothCode.trim()
        val matchingLines = allTenantTickets.filter { t ->
            val matchesBooth = t.boothId == booth.id ||
                (targetBoothCode.isNotBlank() && t.boothCode.equals(targetBoothCode, ignoreCase = true))
            !t.isPosDraft &&
                matchesBooth &&
                t.drawId == draw.id &&
                dayKeyOf(t.createdAt, timeZone) == targetDateKey
        }

        val reportsByFolio = deletedReports
            .filter { r ->
                val matchesBooth = r.boothId == booth.id ||
                    (targetBoothCode.isNotBlank() && r.boothCode.equals(targetBoothCode, ignoreCase = true))
                matchesBooth && r.drawId == draw.id && r.drawDateKey == targetDateKey
            }
            .associateBy { it.ticketFolioUuid }

        val grouped = matchingLines
            .groupBy { it.ticketFolioUuid }
            .map { (folioUuid, lines) ->
                val sortedLines = lines.sortedBy { it.createdAt }
                val first = sortedLines.first()
                val report = reportsByFolio[folioUuid]
                val sellerUser = usersById[first.sellerId]
                val sellerRole = sellerUser?.roleEnum
                    ?: report?.originalSellerRoleEnum
                    ?: UserRole.SELLER
                val sellerName = sellerUser?.fullName
                    ?: report?.originalSellerName?.takeIf { it.isNotBlank() }
                    ?: "Usuario del Puesto"
                val isVoided = sortedLines.all { it.isVoided }
                val totalPaid = if (first.isLoyaltyFreeTicket) 0.0 else sortedLines.sumOf { it.amount }
                val totalPrizeAmt = sortedLines.sumOf { it.prizeAmount }
                val groupPrizeStatus = when {
                    sortedLines.any { it.isPrizePaid || it.prizePayoutStatusEnum == PrizePayoutStatus.PAID } ->
                        PrizePayoutStatus.PAID
                    sortedLines.any { it.prizePayoutStatusEnum == PrizePayoutStatus.PENDING_PAYOUT } ->
                        PrizePayoutStatus.PENDING_PAYOUT
                    sortedLines.any { it.prizePayoutStatusEnum == PrizePayoutStatus.NO_WINNER } ->
                        PrizePayoutStatus.NO_WINNER
                    else -> PrizePayoutStatus.NONE
                }
                BoothTicketGroup(
                    folioUuid = folioUuid,
                    shortTicketId = formatShortTicketId(folioUuid),
                    qrCodeHash = first.qrCodeHash,
                    boothId = booth.id,
                    boothCode = first.boothCode.ifBlank { booth.displayBoothCode },
                    boothName = first.boothName.ifBlank { booth.name },
                    raffleName = booth.raffleName,
                    drawId = draw.id,
                    drawName = draw.name,
                    drawColorHex = draw.colorHex,
                    drawDateKey = targetDateKey,
                    sellerId = first.sellerId,
                    sellerName = sellerName,
                    sellerRole = sellerRole,
                    sellerRoleLabel = sellerRole.labelEs,
                    customerCode = first.customerCode,
                    customerNameEnc = first.customerNameEnc,
                    paymentMethod = first.paymentEnum,
                    currency = first.currencyEnum,
                    items = sortedLines.map { CartLineItem(number = it.number, amount = it.amount) },
                    numbersCount = sortedLines.size,
                    totalPaid = totalPaid,
                    isLoyaltyFreeTicket = first.isLoyaltyFreeTicket,
                    isVoided = isVoided,
                    reprintCount = first.reprintCount,
                    isPrizePaid = first.isPrizePaid,
                    prizePayoutStatus = groupPrizeStatus,
                    prizeAmount = totalPrizeAmt,
                    royaltyCode = first.royaltyCode,
                    physicalPrinted = first.physicalPrinted,
                    createdAt = first.createdAt,
                    canDelete = !isVoided && !isFinished,
                    deletionReport = report
                )
            }

        // Order strictly by sale time DESC (de mayor a menor)
        val soldTickets = grouped
            .filter { !it.isVoided }
            .sortedByDescending { it.createdAt }

        val deletedTickets = grouped
            .filter { it.isVoided }
            .sortedByDescending { it.createdAt }

        // Distinct users (Seller / Rotator) who sold tickets in this booth + date + draw
        val contributors = grouped
            .groupBy { it.sellerId }
            .values
            .map { userTickets ->
                val sample = userTickets.first()
                TicketSellerContributor(
                    userId = sample.sellerId,
                    fullName = sample.sellerName,
                    role = sample.sellerRole,
                    roleLabel = sample.sellerRoleLabel,
                    soldTicketCount = userTickets.count { !it.isVoided },
                    deletedTicketCount = userTickets.count { it.isVoided }
                )
            }
            .sortedWith(compareByDescending<TicketSellerContributor> { it.soldTicketCount + it.deletedTicketCount }.thenBy { it.fullName })

        return SellerTicketsSearchResult(
            boothId = booth.id,
            boothCode = booth.displayBoothCode,
            boothName = booth.name,
            draw = draw,
            dateKey = targetDateKey,
            dateDisplay = targetDateDisplay,
            isDrawFinished = isFinished,
            drawStatusLabel = statusLabel,
            contributors = contributors,
            soldTickets = soldTickets,
            deletedTickets = deletedTickets,
            soldTicketsCount = soldTickets.size,
            deletedTicketsCount = deletedTickets.size,
            totalSoldAmount = soldTickets.sumOf { it.totalPaid },
            totalDeletedAmount = deletedTickets.sumOf { it.totalPaid },
            hasResults = soldTickets.isNotEmpty() || deletedTickets.isNotEmpty()
        )
    }
}
