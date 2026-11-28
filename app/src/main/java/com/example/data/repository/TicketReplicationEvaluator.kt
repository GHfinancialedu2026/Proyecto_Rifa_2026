package com.example.data.repository

import com.example.data.local.*
import java.util.TimeZone
import kotlin.math.round

/**
 * Ticket loaded from the database after scanning a QR code (or Folio) of a ticket
 * previously sold by any internal user.
 */
data class ScannedInternalTicket(
    val folioUuid: String,
    val qrCodeHash: String,
    val tenantId: String,
    val originalDrawId: String,
    val originalDrawName: String,
    val originalBoothId: String,
    val originalBoothName: String,
    val originalSellerId: String,
    val originalSellerName: String,
    val originalSellerRoleLabel: String,
    val originalCustomerName: String,
    val originalPaymentMethod: PaymentMethod,
    val originalCreatedAt: Long,
    val items: List<CartLineItem>,
    val unitTicketTotal: Double
)

/**
 * Evaluation of replicating a scanned ticket into one specific active draw of the current day/date,
 * respecting the seller's booth configuration (SalesRegime, salesLimit, localSalesCapForDraw,
 * permittedDrawIds) and global draw risk caps.
 */
data class ActiveDrawReplicationCandidate(
    val draw: DrawEntity,
    val dailyIdentifier: String,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val cutoffTime: String,
    val remainingMillis: Long,
    val localDrawPrizeCap: Double,
    val isEligible: Boolean,
    val normalizedItems: List<CartLineItem>,
    val validationMessage: String,
    val appliedRuleLabel: String = "",
    val restrictedNumbersInCart: List<String> = emptyList()
)

/**
 * Complete charge breakdown presented to the seller before confirming single or multi-draw replication.
 */
data class MultiDrawChargeSummary(
    val dateDisplay: String,
    val unitTicketTotal: Double,
    val linesPerTicket: Int,
    val selectedDraws: List<ActiveDrawReplicationCandidate>,
    val totalDrawsCount: Int,
    val grandTotalToCharge: Double,
    val boothName: String,
    val salesRegime: SalesRegime,
    val capMode: CapMode,
    val perNumberLimit: Double
)

/**
 * Aggregated result emitted when replicating a scanned ticket across one or multiple active draws.
 */
data class MultiDrawSaleReceiptResult(
    val sourceFolioUuid: String,
    val sourceQrCode: String,
    val receipts: List<TicketReceiptResult>,
    val grandTotalCharged: Double,
    val dateDisplay: String,
    val timestamp: Long
)

object TicketReplicationEvaluator {

    private val pr1CodeRegex = Regex("""PR1-[A-Za-z0-9]+-[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
    private val uuidRegex = Regex(
        """[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"""
    )

    /**
     * Extracts a clean QR verification code (`PR1-...`) or Folio UUID from a raw scanned QR payload
     * or shared receipt text.
     */
    fun extractTicketCodeFromQrPayload(rawPayload: String): String {
        val trimmed = rawPayload.trim()
        if (trimmed.isBlank()) return ""
        pr1CodeRegex.find(trimmed)?.let { return it.value.uppercase() }
        uuidRegex.find(trimmed)?.let { return it.value }
        return trimmed
            .removePrefix("QR:")
            .removePrefix("qr:")
            .trim()
    }

    /**
     * When the booth operates under [SalesRegime.CONDITIONAL], orders replicated lines with
     * permitted numbers first and restricted numbers second (preserving amounts and relative order)
     * so valid combinations from another draw aren't rejected solely by entry order while still
     * strictly enforcing all P0 rules (0)-(5) and zero standalone restricted sales.
     */
    fun orderItemsForBoothRegime(
        items: List<CartLineItem>,
        rulesMap: Map<String, NumberRuleEntity>,
        regime: SalesRegime
    ): List<CartLineItem> {
        if (regime != SalesRegime.CONDITIONAL) return items
        val permitted = items.filter { rulesMap[it.number]?.isRestricted != true }
        val restricted = items.filter { rulesMap[it.number]?.isRestricted == true }
        return permitted + restricted
    }

    /**
     * Evaluates whether [items] can be sold on [draw] today ([serverNowMillis]) under [booth]'s
     * active configuration and current accumulated tickets/caps.
     */
    fun evaluateCandidateDraw(
        draw: DrawEntity,
        booth: BoothEntity,
        items: List<CartLineItem>,
        rulesForDraw: List<NumberRuleEntity>,
        existingActiveTicketsForDraw: List<TicketSaleEntity>,
        todayRegistryEntry: DailyDrawRegistryEntity?,
        serverNowMillis: Long,
        globalOperationsPaused: Boolean = false,
        customer: CustomerEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ActiveDrawReplicationCandidate {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val todayDisplay = DailyDrawRegistryBuilder.displayDateOf(serverNowMillis, timeZone)
        val dailyId = todayRegistryEntry?.dailyIdentifier?.takeIf { it.isNotBlank() }
            ?: DailyDrawRegistryBuilder.generateDailyIdentifier(draw.id, todayKey)
        val remainingMs = RestrictedNumberValidator.remainingMillisUntilCutoff(draw, serverNowMillis, timeZone)
            ?.coerceAtLeast(0L) ?: 0L
        val localCap = booth.localSalesCapForDraw(draw.id)
        val rulesMap = rulesForDraw.associateBy { it.number }
        val regime = booth.salesRegimeEnum
        val normalizedItems = orderItemsForBoothRegime(items, rulesMap, regime)
        val restrictedInCart = normalizedItems
            .filter { rulesMap[it.number]?.isRestricted == true }
            .map { it.number }
            .distinct()
            .sorted()

        fun fail(reason: String): ActiveDrawReplicationCandidate = ActiveDrawReplicationCandidate(
            draw = draw,
            dailyIdentifier = dailyId,
            drawDateKey = todayKey,
            drawDateDisplay = todayDisplay,
            cutoffTime = draw.cutoffTime,
            remainingMillis = remainingMs,
            localDrawPrizeCap = localCap,
            isEligible = false,
            normalizedItems = normalizedItems,
            validationMessage = reason,
            restrictedNumbersInCart = restrictedInCart
        )

        if (globalOperationsPaused) {
            return fail("Operaciones globales pausadas por el Dueño.")
        }
        if (booth.isSuspended) {
            return fail("El puesto '${booth.name}' se encuentra suspendido.")
        }
        if (booth.permittedDrawIds.isNotEmpty() && draw.id !in booth.permittedDrawIds) {
            return fail("El puesto '${booth.name}' no tiene habilitado el sorteo '${draw.name}'.")
        }
        if (draw.isClosed || draw.isAutoBlocked || !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)) {
            return fail("El sorteo '${draw.name}' ya cerró o está bloqueado.")
        }
        if (!DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                draw = draw,
                serverNowMillis = serverNowMillis,
                targetDateKey = todayKey,
                timeZone = timeZone,
                todayRegistryEntry = todayRegistryEntry
            )
        ) {
            return fail("El sorteo '${draw.name}' no está activo para la fecha actual ($todayDisplay).")
        }
        if (normalizedItems.isEmpty()) {
            return fail("El boleto no contiene líneas válidas para replicar.")
        }

        // 1. Booth Sales Regime: P0 Restricted Number Bundling Rules (0)-(5)
        var appliedRule = regime.labelEs
        if (regime == SalesRegime.CONDITIONAL) {
            val validation = RestrictedNumberValidator.validateCart(normalizedItems, rulesMap)
            if (!validation.isValid) {
                return fail(validation.message)
            }
            if (validation.appliedRuleLabel.isNotBlank()) {
                appliedRule = validation.appliedRuleLabel
            }

            // Per-buyer restricted number cap (only when a registered customer is linked)
            if (customer != null) {
                val cartRestrictedAmt = normalizedItems
                    .filter { rulesMap[it.number]?.isRestricted == true }
                    .sumOf { it.amount }
                if (cartRestrictedAmt > 0.0) {
                    val buyerPrevRestricted = existingActiveTicketsForDraw
                        .filter { it.customerId == customer.id && rulesMap[it.number]?.isRestricted == true }
                        .sumOf { it.amount }
                    if (buyerPrevRestricted + cartRestrictedAmt > draw.maxRestrictedPerBuyer + 0.0001) {
                        return fail(
                            "Límite por comprador (${customer.uniqueCode}) en restringidos excedido " +
                                "(C$ ${"%.2f".format(buyerPrevRestricted + cartRestrictedAmt)} / C$ ${"%.2f".format(draw.maxRestrictedPerBuyer)})."
                        )
                    }
                }
            }
        }

        // 2. Booth Per-Number Single-Ticket Limit, Custom Optical Matrix Cap, & Booth Local Prize Cap
        val volumeByNumber = existingActiveTicketsForDraw
            .groupBy { it.number }
            .mapValues { e -> e.value.sumOf { it.amount } }
            .toMutableMap()

        if (regime != SalesRegime.FREE_UNLIMITED) {
            val ticketAmountByNumber = mutableMapOf<String, Double>()
            for (line in normalizedItems) {
                val ticketNumTotal = (ticketAmountByNumber[line.number] ?: 0.0) + line.amount
                if (ticketNumTotal > booth.salesLimit + 0.0001) {
                    return fail(
                        "Nº ${line.number} excede el límite por número del puesto '${booth.name}' " +
                            "(C$ ${"%.2f".format(ticketNumTotal)} / máx. C$ ${"%.2f".format(booth.salesLimit)})."
                    )
                }
                ticketAmountByNumber[line.number] = ticketNumTotal

                val projected = (volumeByNumber[line.number] ?: 0.0) + line.amount
                val customCap = rulesMap[line.number]?.customCap
                if (customCap != null && customCap > 0.0 && projected > customCap + 0.0001) {
                    return fail(
                        "Tope manual excedido para Nº ${line.number} " +
                            "(C$ ${"%.2f".format(projected)} / máx. C$ ${"%.2f".format(customCap)})."
                    )
                }
                volumeByNumber[line.number] = projected
            }

            // Per-draw local prize cap assigned to this booth
            val boothVolumeByNumber = mutableMapOf<String, Double>()
            existingActiveTicketsForDraw
                .filter { it.boothId == booth.id }
                .forEach { t ->
                    boothVolumeByNumber[t.number] = (boothVolumeByNumber[t.number] ?: 0.0) + t.amount
                }
            for (line in normalizedItems) {
                boothVolumeByNumber[line.number] = (boothVolumeByNumber[line.number] ?: 0.0) + line.amount
            }
            val offendingLocal = normalizedItems.map { it.number }.distinct()
                .map { num -> num to ((boothVolumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
                .firstOrNull { (_, eqPrize) -> eqPrize > localCap + 0.0001 }
            if (offendingLocal != null) {
                val (badNum, projectedBoothEqPrize) = offendingLocal
                val maxLocalSale = localCap / draw.payoutMultiplier.coerceAtLeast(1.0)
                return fail(
                    "Tope de premio local del puesto excedido en Nº $badNum " +
                        "(C$ ${"%.2f".format(projectedBoothEqPrize)} > C$ ${"%.2f".format(localCap)}; " +
                        "máx. C$ ${"%.2f".format(maxLocalSale)}/Nº)."
                )
            }
        } else {
            for (line in normalizedItems) {
                volumeByNumber[line.number] = (volumeByNumber[line.number] ?: 0.0) + line.amount
            }
        }

        // 3. Global Draw Max Equivalent Prize / Risk Loss Cap
        val offendingGlobal = normalizedItems.map { it.number }.distinct()
            .map { num -> num to ((volumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
            .firstOrNull { (_, eqPrize) -> eqPrize > draw.maxTotalRiskCap + 0.0001 }
        if (offendingGlobal != null) {
            val (badNum, projectedEqPrize) = offendingGlobal
            val maxGlobalSale = draw.maxTotalRiskCap / draw.payoutMultiplier.coerceAtLeast(1.0)
            return fail(
                "Tope máximo de premio del sorteo excedido en Nº $badNum " +
                    "(C$ ${"%.2f".format(projectedEqPrize)} > C$ ${"%.2f".format(draw.maxTotalRiskCap)}; " +
                    "máx. C$ ${"%.2f".format(maxGlobalSale)}/Nº)."
            )
        }

        val okMsg = if (restrictedInCart.isNotEmpty() && regime == SalesRegime.CONDITIONAL) {
            "Apto según config. del puesto ($appliedRule • Restringidos: ${restrictedInCart.joinToString(", ")})"
        } else {
            "Apto para venta según config. del puesto (${regime.labelEs})"
        }

        return ActiveDrawReplicationCandidate(
            draw = draw,
            dailyIdentifier = dailyId,
            drawDateKey = todayKey,
            drawDateDisplay = todayDisplay,
            cutoffTime = draw.cutoffTime,
            remainingMillis = remainingMs,
            localDrawPrizeCap = localCap,
            isEligible = true,
            normalizedItems = normalizedItems,
            validationMessage = okMsg,
            appliedRuleLabel = appliedRule,
            restrictedNumbersInCart = restrictedInCart
        )
    }

    /**
     * Returns all draws permitted for [booth] that are currently AVAILABLE & ACTIVE
     * on today's date ([serverNowMillis]), sorted by cutoff ascending, with live booth
     * validation status for replicating [items].
     */
    fun buildActiveDrawCandidatesForToday(
        booth: BoothEntity,
        tenantDraws: List<DrawEntity>,
        items: List<CartLineItem>,
        allTenantNumberRules: List<NumberRuleEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        dailyRegistryEntries: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        globalOperationsPaused: Boolean = false,
        customer: CustomerEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ActiveDrawReplicationCandidate> {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val todayRegistryByDrawId = dailyRegistryEntries
            .filter { it.drawDateKey == todayKey }
            .associateBy { it.drawId }

        val permitted = if (booth.permittedDrawIds.isNotEmpty()) {
            tenantDraws.filter { it.id in booth.permittedDrawIds }
        } else {
            tenantDraws
        }

        val activeTodayDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(permitted)
            .filter { draw ->
                !draw.isClosed &&
                    !draw.isAutoBlocked &&
                    RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone) &&
                    DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                        draw = draw,
                        serverNowMillis = serverNowMillis,
                        targetDateKey = todayKey,
                        timeZone = timeZone,
                        todayRegistryEntry = todayRegistryByDrawId[draw.id]
                    )
            }

        val rulesByDraw = allTenantNumberRules.groupBy { it.drawId }
        val activeTicketsByDraw = allTenantTickets
            .filter { !it.isVoided }
            .groupBy { it.drawId }

        return activeTodayDraws.map { draw ->
            evaluateCandidateDraw(
                draw = draw,
                booth = booth,
                items = items,
                rulesForDraw = rulesByDraw[draw.id].orEmpty(),
                existingActiveTicketsForDraw = activeTicketsByDraw[draw.id].orEmpty(),
                todayRegistryEntry = todayRegistryByDrawId[draw.id],
                serverNowMillis = serverNowMillis,
                globalOperationsPaused = globalOperationsPaused,
                customer = customer,
                timeZone = timeZone
            )
        }
    }

    /**
     * Computes the complete charge breakdown for the selected active draws.
     */
    fun buildChargeSummary(
        sourceTicket: ScannedInternalTicket,
        selectedCandidates: List<ActiveDrawReplicationCandidate>,
        booth: BoothEntity,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): MultiDrawChargeSummary {
        val unitTotal = round(sourceTicket.items.sumOf { it.amount } * 100.0) / 100.0
        val count = selectedCandidates.size
        val grandTotal = round(unitTotal * count * 100.0) / 100.0
        return MultiDrawChargeSummary(
            dateDisplay = DailyDrawRegistryBuilder.displayDateOf(serverNowMillis, timeZone),
            unitTicketTotal = unitTotal,
            linesPerTicket = sourceTicket.items.size,
            selectedDraws = selectedCandidates,
            totalDrawsCount = count,
            grandTotalToCharge = grandTotal,
            boothName = booth.name,
            salesRegime = booth.salesRegimeEnum,
            capMode = booth.capModeEnum,
            perNumberLimit = booth.salesLimit
        )
    }
}
