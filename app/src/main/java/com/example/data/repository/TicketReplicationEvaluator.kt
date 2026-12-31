package com.example.data.repository

import com.example.data.local.*
import java.util.Calendar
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
 * Represents a single independent (draw + date) selection target when replicating a scanned QR ticket.
 * Each target generates its own independent sale, folio (#Fac), QR code, and physical invoice.
 */
data class DrawDateReplicationTarget(
    val draw: DrawEntity,
    val targetDateKey: String,
    val targetDateMillis: Long
) {
    val selectionKey: String
        get() = "${draw.id}|$targetDateKey"
}

/**
 * Evaluation of replicating a scanned ticket into one specific available draw on a selected date
 * (today or a future available date), respecting the seller's booth configuration (SalesRegime,
 * salesLimit, localSalesCapForDraw, permittedDrawIds) and global draw risk caps.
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
    val restrictedNumbersInCart: List<String> = emptyList(),
    val targetDateMillis: Long = 0L
) {
    val selectionKey: String
        get() = "${draw.id}|$drawDateKey"

    fun toTarget(fallbackMillis: Long): DrawDateReplicationTarget = DrawDateReplicationTarget(
        draw = draw,
        targetDateKey = drawDateKey,
        targetDateMillis = if (targetDateMillis > 0L) targetDateMillis else fallbackMillis
    )
}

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

/**
 * Direct POS sale request for a single independent (draw + date) invoice with its own
 * list of number/amount lines. Used when selling for other active draws and/or future dates
 * and charging the combined total of all prepared invoices.
 */
data class MultiDrawDirectInvoiceRequest(
    val draw: DrawEntity,
    val targetDateKey: String,
    val targetDateMillis: Long,
    val items: List<CartLineItem>
) {
    val selectionKey: String
        get() = "${draw.id}|$targetDateKey"

    val invoiceTotal: Double
        get() = round(items.sumOf { it.amount } * 100.0) / 100.0
}

/**
 * Complete multi-invoice evaluation & combined total summary for direct multi-draw / future-date sales.
 */
data class DirectMultiInvoiceChargeSummary(
    val dateDisplay: String,
    val evaluatedInvoices: List<ActiveDrawReplicationCandidate>,
    val totalInvoicesCount: Int,
    val validInvoicesCount: Int,
    val invalidInvoicesCount: Int,
    val totalLinesCount: Int,
    val grandTotalToCharge: Double,
    val boothName: String,
    val salesRegime: SalesRegime,
    val capMode: CapMode,
    val perNumberLimit: Double
) {
    val allValid: Boolean
        get() = evaluatedInvoices.isNotEmpty() && invalidInvoicesCount == 0
}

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
     * Resolves the effective sale timestamp for a selected [targetDateMillis]:
     * - If [targetDateMillis] is today (same yyyy-MM-dd as [serverNowMillis]), returns [serverNowMillis].
     * - If [targetDateMillis] is a future date, maps the current time-of-day onto that calendar date
     *   in [timeZone] so `dayKeyOf(result, timeZone)` matches the selected date cleanly.
     */
    fun resolveEffectiveSaleTimestampForDate(
        targetDateMillis: Long,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val targetKey = DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis, timeZone)
        if (targetKey == todayKey) return serverNowMillis

        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = serverNowMillis }
        val targetCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = DailyDrawRegistryBuilder.startOfDayMillis(targetDateMillis, timeZone)
            set(Calendar.HOUR_OF_DAY, nowCal.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, nowCal.get(Calendar.MINUTE))
            set(Calendar.SECOND, nowCal.get(Calendar.SECOND))
            set(Calendar.MILLISECOND, nowCal.get(Calendar.MILLISECOND))
        }
        return targetCal.timeInMillis
    }

    /**
     * Evaluates whether [items] can be sold on [draw] for the selected date ([targetDateMillis])
     * under [booth]'s active configuration and accumulated tickets/caps for that draw and date.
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
        timeZone: TimeZone = TimeZone.getDefault(),
        targetDateMillis: Long = serverNowMillis
    ): ActiveDrawReplicationCandidate {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val effectiveTargetMillis = resolveEffectiveSaleTimestampForDate(targetDateMillis, serverNowMillis, timeZone)
        val targetDateKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveTargetMillis, timeZone)
        val targetDateDisplay = DailyDrawRegistryBuilder.displayDateOf(effectiveTargetMillis, timeZone)
        val isToday = targetDateKey == todayKey
        val isPastDate = targetDateKey < todayKey

        val dailyId = todayRegistryEntry
            ?.takeIf { it.drawId == draw.id && it.drawDateKey == targetDateKey }
            ?.dailyIdentifier
            ?.takeIf { it.isNotBlank() }
            ?: DailyDrawRegistryBuilder.generateDailyIdentifier(draw.id, targetDateKey)

        val remainingMs = if (isToday) {
            RestrictedNumberValidator.remainingMillisUntilCutoff(draw, serverNowMillis, timeZone)
                ?.coerceAtLeast(0L) ?: 0L
        } else if (!isPastDate) {
            val hm = RestrictedNumberValidator.parseCutoffHourMinute(draw.cutoffTime)
            if (hm != null) {
                val cutoffCal = Calendar.getInstance(timeZone).apply {
                    timeInMillis = DailyDrawRegistryBuilder.startOfDayMillis(effectiveTargetMillis, timeZone)
                    set(Calendar.HOUR_OF_DAY, hm.first)
                    set(Calendar.MINUTE, hm.second)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                (cutoffCal.timeInMillis - serverNowMillis).coerceAtLeast(0L)
            } else 0L
        } else {
            0L
        }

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
            drawDateKey = targetDateKey,
            drawDateDisplay = targetDateDisplay,
            cutoffTime = draw.cutoffTime,
            remainingMillis = remainingMs,
            localDrawPrizeCap = localCap,
            isEligible = false,
            normalizedItems = normalizedItems,
            validationMessage = reason,
            restrictedNumbersInCart = restrictedInCart,
            targetDateMillis = effectiveTargetMillis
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
        if (isPastDate) {
            return fail("La fecha $targetDateDisplay ya pasó y no admite ventas.")
        }
        if (draw.isClosed || draw.isAutoBlocked) {
            return fail("El sorteo '${draw.name}' está cerrado o bloqueado.")
        }
        if (isToday) {
            if (!RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)) {
                return fail("El sorteo '${draw.name}' ya cerró o superó su hora límite (${draw.cutoffTime}).")
            }
            if (!DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                    draw = draw,
                    serverNowMillis = serverNowMillis,
                    targetDateKey = targetDateKey,
                    timeZone = timeZone,
                    todayRegistryEntry = todayRegistryEntry
                )
            ) {
                return fail("El sorteo '${draw.name}' no está activo para la fecha actual ($targetDateDisplay).")
            }
        } else {
            val matchingRegistry = todayRegistryEntry?.takeIf {
                it.drawId == draw.id && it.drawDateKey == targetDateKey
            }
            if (matchingRegistry != null && !matchingRegistry.winningNumber.isNullOrBlank()) {
                return fail("El sorteo '${draw.name}' ya tiene ganador declarado para el $targetDateDisplay.")
            }
        }
        if (normalizedItems.isEmpty()) {
            return fail("El boleto no contiene líneas válidas para replicar.")
        }

        // Scope accumulated ticket volume strictly to the selected date (and draw)
        val dateScopedTickets = existingActiveTicketsForDraw.filter {
            DailyDrawRegistryBuilder.dayKeyOf(it.createdAt, timeZone) == targetDateKey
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
                    val buyerPrevRestricted = dateScopedTickets
                        .filter { it.customerId == customer.id && rulesMap[it.number]?.isRestricted == true }
                        .sumOf { it.amount }
                    if (buyerPrevRestricted + cartRestrictedAmt > draw.maxRestrictedPerBuyer + 0.0001) {
                        return fail(
                            "Límite por comprador (${customer.uniqueCode}) en restringidos excedido " +
                                "(${formatNetCordobas(buyerPrevRestricted + cartRestrictedAmt)} / ${formatNetCordobas(draw.maxRestrictedPerBuyer)})."
                        )
                    }
                }
            }
        }

        // 2. Booth Per-Number Single-Ticket Limit, Custom Optical Matrix Cap, & Booth Local Prize Cap
        val volumeByNumber = dateScopedTickets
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
                            "(${formatNetCordobas(ticketNumTotal)} / máx. ${formatNetCordobas(booth.salesLimit)})."
                    )
                }
                ticketAmountByNumber[line.number] = ticketNumTotal

                val projected = (volumeByNumber[line.number] ?: 0.0) + line.amount
                val customCap = rulesMap[line.number]?.customCap
                if (customCap != null && customCap > 0.0 && projected > customCap + 0.0001) {
                    return fail(
                        "Tope manual excedido para Nº ${line.number} " +
                            "(${formatNetCordobas(projected)} / máx. ${formatNetCordobas(customCap)})."
                    )
                }
                volumeByNumber[line.number] = projected
            }

            // Per-draw local prize cap assigned to this booth
            val boothVolumeByNumber = mutableMapOf<String, Double>()
            dateScopedTickets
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
                        "(${formatNetCordobas(projectedBoothEqPrize)} > ${formatNetCordobas(localCap)}; " +
                        "máx. ${formatNetCordobas(maxLocalSale)}/Nº)."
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
                    "(${formatNetCordobas(projectedEqPrize)} > ${formatNetCordobas(draw.maxTotalRiskCap)}; " +
                    "máx. ${formatNetCordobas(maxGlobalSale)}/Nº)."
            )
        }

        // 4. General Sales Department Rule: > C$ 40 cannot be sold alone without at least another distinct number >= C$ 40
        val highValueRuleValidation = RestrictedNumberValidator.validateHighValueCompanionRule(normalizedItems)
        if (!highValueRuleValidation.isValid) {
            return fail(highValueRuleValidation.message)
        }

        val okMsg = if (restrictedInCart.isNotEmpty() && regime == SalesRegime.CONDITIONAL) {
            "Apto según config. del puesto ($appliedRule • Restringidos: ${restrictedInCart.joinToString(", ")})"
        } else {
            "Apto para venta según config. del puesto (${regime.labelEs})"
        }

        return ActiveDrawReplicationCandidate(
            draw = draw,
            dailyIdentifier = dailyId,
            drawDateKey = targetDateKey,
            drawDateDisplay = targetDateDisplay,
            cutoffTime = draw.cutoffTime,
            remainingMillis = remainingMs,
            localDrawPrizeCap = localCap,
            isEligible = true,
            normalizedItems = normalizedItems,
            validationMessage = okMsg,
            appliedRuleLabel = appliedRule,
            restrictedNumbersInCart = restrictedInCart,
            targetDateMillis = effectiveTargetMillis
        )
    }

    /**
     * Returns all draws permitted for [booth] that are AVAILABLE for [targetDateMillis]
     * (today's active open draws, or future dates' open draws), sorted by cutoff ascending.
     */
    fun buildAvailableDrawCandidatesForDate(
        booth: BoothEntity,
        tenantDraws: List<DrawEntity>,
        items: List<CartLineItem>,
        allTenantNumberRules: List<NumberRuleEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        dailyRegistryEntries: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        targetDateMillis: Long = serverNowMillis,
        globalOperationsPaused: Boolean = false,
        customer: CustomerEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ActiveDrawReplicationCandidate> {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val effectiveTargetMillis = resolveEffectiveSaleTimestampForDate(targetDateMillis, serverNowMillis, timeZone)
        val targetDateKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveTargetMillis, timeZone)
        if (targetDateKey < todayKey) return emptyList()

        val targetRegistryByDrawId = dailyRegistryEntries
            .filter { it.drawDateKey == targetDateKey }
            .associateBy { it.drawId }

        val permitted = if (booth.permittedDrawIds.isNotEmpty()) {
            tenantDraws.filter { it.id in booth.permittedDrawIds }
        } else {
            tenantDraws
        }

        val isToday = targetDateKey == todayKey
        val availableDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(permitted)
            .filter { draw ->
                if (draw.isClosed || draw.isAutoBlocked) return@filter false
                if (isToday) {
                    RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone) &&
                        DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                            draw = draw,
                            serverNowMillis = serverNowMillis,
                            targetDateKey = targetDateKey,
                            timeZone = timeZone,
                            todayRegistryEntry = targetRegistryByDrawId[draw.id]
                        )
                } else {
                    val reg = targetRegistryByDrawId[draw.id]
                    reg == null || reg.winningNumber.isNullOrBlank()
                }
            }

        val rulesByDraw = allTenantNumberRules.groupBy { it.drawId }
        val activeTicketsByDraw = allTenantTickets
            .filter { !it.isVoided && DailyDrawRegistryBuilder.dayKeyOf(it.createdAt, timeZone) == targetDateKey }
            .groupBy { it.drawId }

        return availableDraws.map { draw ->
            evaluateCandidateDraw(
                draw = draw,
                booth = booth,
                items = items,
                rulesForDraw = rulesByDraw[draw.id].orEmpty(),
                existingActiveTicketsForDraw = activeTicketsByDraw[draw.id].orEmpty(),
                todayRegistryEntry = targetRegistryByDrawId[draw.id],
                serverNowMillis = serverNowMillis,
                globalOperationsPaused = globalOperationsPaused,
                customer = customer,
                timeZone = timeZone,
                targetDateMillis = effectiveTargetMillis
            )
        }
    }

    /**
     * Backward-compatible wrapper returning all draws permitted for [booth] that are currently
     * AVAILABLE & ACTIVE on today's date ([serverNowMillis]).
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
    ): List<ActiveDrawReplicationCandidate> = buildAvailableDrawCandidatesForDate(
        booth = booth,
        tenantDraws = tenantDraws,
        items = items,
        allTenantNumberRules = allTenantNumberRules,
        allTenantTickets = allTenantTickets,
        dailyRegistryEntries = dailyRegistryEntries,
        serverNowMillis = serverNowMillis,
        targetDateMillis = serverNowMillis,
        globalOperationsPaused = globalOperationsPaused,
        customer = customer,
        timeZone = timeZone
    )

    /**
     * Computes the complete charge breakdown for all selected (draw, date) targets,
     * sorted chronologically so independent invoices are emitted in clean date/cutoff order.
     */
    fun buildChargeSummary(
        sourceTicket: ScannedInternalTicket,
        selectedCandidates: List<ActiveDrawReplicationCandidate>,
        booth: BoothEntity,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): MultiDrawChargeSummary {
        val ordered = selectedCandidates.sortedWith(
            compareBy<ActiveDrawReplicationCandidate> { it.drawDateKey }
                .thenBy { it.cutoffTime }
                .thenBy { it.draw.name }
        )
        val unitTotal = round(sourceTicket.items.sumOf { it.amount } * 100.0) / 100.0
        val count = ordered.size
        val grandTotal = round(unitTotal * count * 100.0) / 100.0
        val distinctDates = ordered.map { it.drawDateDisplay }.distinct()
        val dateSummary = when {
            distinctDates.isEmpty() -> DailyDrawRegistryBuilder.displayDateOf(serverNowMillis, timeZone)
            distinctDates.size == 1 -> distinctDates.first()
            else -> distinctDates.joinToString(" • ")
        }
        return MultiDrawChargeSummary(
            dateDisplay = dateSummary,
            unitTicketTotal = unitTotal,
            linesPerTicket = sourceTicket.items.size,
            selectedDraws = ordered,
            totalDrawsCount = count,
            grandTotalToCharge = grandTotal,
            boothName = booth.name,
            salesRegime = booth.salesRegimeEnum,
            capMode = booth.capModeEnum,
            perNumberLimit = booth.salesLimit
        )
    }

    /**
     * Evaluates a batch of direct multi-draw / future-date invoice requests (each with its own
     * draw, target date, and line items) and computes the combined grand total across all invoices.
     */
    fun evaluateDirectMultiInvoices(
        requests: List<MultiDrawDirectInvoiceRequest>,
        booth: BoothEntity,
        allTenantNumberRules: List<NumberRuleEntity>,
        allTenantTickets: List<TicketSaleEntity>,
        dailyRegistryEntries: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        globalOperationsPaused: Boolean = false,
        customer: CustomerEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): DirectMultiInvoiceChargeSummary {
        val orderedRequests = requests
            .filter { it.items.isNotEmpty() }
            .sortedWith(
                compareBy<MultiDrawDirectInvoiceRequest> { it.targetDateKey }
                    .thenBy { it.draw.cutoffTime }
                    .thenBy { it.draw.name }
            )
        val rulesByDraw = allTenantNumberRules.groupBy { it.drawId }
        val registryByDrawAndDate = dailyRegistryEntries.associateBy { "${it.drawId}|${it.drawDateKey}" }

        val evaluated = orderedRequests.map { req ->
            val effectiveMillis = resolveEffectiveSaleTimestampForDate(req.targetDateMillis, serverNowMillis, timeZone)
            val dateKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveMillis, timeZone)
            val dateScopedTickets = allTenantTickets.filter {
                it.drawId == req.draw.id &&
                    !it.isVoided &&
                    DailyDrawRegistryBuilder.dayKeyOf(it.createdAt, timeZone) == dateKey
            }
            evaluateCandidateDraw(
                draw = req.draw,
                booth = booth,
                items = req.items,
                rulesForDraw = rulesByDraw[req.draw.id].orEmpty(),
                existingActiveTicketsForDraw = dateScopedTickets,
                todayRegistryEntry = registryByDrawAndDate["${req.draw.id}|$dateKey"],
                serverNowMillis = serverNowMillis,
                globalOperationsPaused = globalOperationsPaused,
                customer = customer,
                timeZone = timeZone,
                targetDateMillis = effectiveMillis
            )
        }

        val validCount = evaluated.count { it.isEligible }
        val invalidCount = evaluated.size - validCount
        val totalLines = evaluated.sumOf { it.normalizedItems.size }
        val grandTotal = round(
            evaluated.sumOf { cand -> cand.normalizedItems.sumOf { it.amount } } * 100.0
        ) / 100.0
        val distinctDates = evaluated.map { it.drawDateDisplay }.distinct()
        val dateSummary = when {
            distinctDates.isEmpty() -> DailyDrawRegistryBuilder.displayDateOf(serverNowMillis, timeZone)
            distinctDates.size == 1 -> distinctDates.first()
            else -> distinctDates.joinToString(" • ")
        }

        return DirectMultiInvoiceChargeSummary(
            dateDisplay = dateSummary,
            evaluatedInvoices = evaluated,
            totalInvoicesCount = evaluated.size,
            validInvoicesCount = validCount,
            invalidInvoicesCount = invalidCount,
            totalLinesCount = totalLines,
            grandTotalToCharge = grandTotal,
            boothName = booth.name,
            salesRegime = booth.salesRegimeEnum,
            capMode = booth.capModeEnum,
            perNumberLimit = booth.salesLimit
        )
    }
}
