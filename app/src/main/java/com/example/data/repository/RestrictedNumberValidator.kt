package com.example.data.repository

import com.example.data.local.BoothEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import com.example.data.local.SalesRegime
import com.example.data.local.TicketSaleEntity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class RestrictedValidationResult(
    val isValid: Boolean,
    val message: String,
    val appliedRuleLabel: String = ""
)

data class CartEntryRejection(
    val number: String,
    val amount: Double,
    val reason: String
)

data class CartEntryBatchValidationResult(
    val updatedCart: List<CartLineItem>,
    val addedItems: List<CartLineItem>,
    val rejectedItems: List<CartEntryRejection>
) {
    val hasRejections: Boolean get() = rejectedItems.isNotEmpty()

    val rejectionSummaryMessage: String?
        get() = when {
            rejectedItems.isEmpty() -> null
            rejectedItems.size == 1 -> rejectedItems.first().reason
            else -> rejectedItems.joinToString("\n") { "• Nº ${it.number}: ${it.reason}" }
        }
}

enum class DrawLiveStatus(val labelEs: String) {
    ACTIVE("Activo • Ventas Abiertas"),
    CLOSING_SOON("Por Cerrar (<15% tiempo)"),
    CLOSED("Cerrado / Bloqueado")
}

object RestrictedNumberValidator {

    /**
     * General Sales Department Rule — High-Value (> C$ 40) Companion Requirement:
     * - A ticket containing a single number can only be sold if that number's value is C$ 40 or less.
     * - Adding a number > C$ 40 is allowed while building the invoice (subject to prize caps,
     *   restricted rules, and booth limits), so the seller can add another distinct number of
     *   C$ 40 or more or delete the draft invoice.
     * - A ticket may include multiple numbers < C$ 40 freely, but if ANY distinct number on the
     *   ticket totals > C$ 40, the ticket must include at least one other distinct number totaling
     *   C$ 40 or more (at least 2 distinct numbers with >= C$ 40).
     */
    const val MAX_SINGLE_NUMBER_TICKET_AMOUNT: Double = 40.0

    fun validateHighValueCompanionRule(
        cart: List<CartLineItem>
    ): RestrictedValidationResult {
        if (cart.isEmpty()) {
            return RestrictedValidationResult(false, "Agregue al menos un número al boleto.")
        }
        val epsilon = 1e-4
        val totalsByDistinctNumber = linkedMapOf<String, Double>()
        for (line in cart) {
            val digits = line.number.filter(Char::isDigit)
            val normalized = if (digits.isNotEmpty()) digits.padStart(2, '0').takeLast(2) else line.number.trim()
            totalsByDistinctNumber[normalized] = (totalsByDistinctNumber[normalized] ?: 0.0) + line.amount
        }

        val overLimitEntries = totalsByDistinctNumber.filterValues {
            it > MAX_SINGLE_NUMBER_TICKET_AMOUNT + epsilon
        }
        if (overLimitEntries.isEmpty()) {
            return RestrictedValidationResult(
                isValid = true,
                message = "Regla general cumplida (todos los números son ≤ C$ 40).",
                appliedRuleLabel = "Regla ≤ C$ 40"
            )
        }

        val qualifyingAtLeast40Count = totalsByDistinctNumber.values.count {
            it + epsilon >= MAX_SINGLE_NUMBER_TICKET_AMOUNT
        }
        if (qualifyingAtLeast40Count >= 2) {
            return RestrictedValidationResult(
                isValid = true,
                message = "Regla general cumplida ($qualifyingAtLeast40Count números de C$ 40 o más en el boleto).",
                appliedRuleLabel = "Regla > C$ 40"
            )
        }

        val (offendingNum, offendingAmt) = overLimitEntries.entries.first()
        val msg = if (totalsByDistinctNumber.size == 1) {
            "No se puede vender un solo número con más de C$ 40 solo en un boleto (Nº $offendingNum: ${formatNetCordobas(offendingAmt)}). Agrega al menos otro número diferente de C$ 40 o más para cobrar e imprimir, o elimina la factura."
        } else {
            "No se puede cobrar e imprimir este boleto: el Nº $offendingNum (${formatNetCordobas(offendingAmt)}) supera C$ 40 y debe llevar como mínimo otro número diferente de C$ 40 o más en el mismo boleto, o elimina la factura."
        }
        return RestrictedValidationResult(
            isValid = false,
            message = msg,
            appliedRuleLabel = "Bloqueo > C$ 40"
        )
    }

    /**
     * P0 CRITICAL PROFITABILITY ENGINE — Exact Restricted Numbers Sales Rules (0–5):
     * - Permitted-first entry sequence strictly enforced.
     * - Zero standalone restricted sales permitted.
     * (0) 1 restricted <= C$10 -> >= 1 permitted on same ticket with value >= restricted.
     * (1) 1 restricted > C$10 -> >= 2 permitted on same ticket, EACH individually >= restricted.
     * (2) 2 restricted -> >= 4 permitted on same ticket, EACH individually >= avg(2 restricted).
     * (3) 3 restricted -> >= 6 permitted (9+ total), EACH individually >= avg(3 restricted).
     * (4) 4 restricted (> C$10) -> >= 8 permitted (12+ total), EACH individually >= avg(4 restricted).
     * (5) Special allowed 5-number variant: 2 restricted (capped max 26) + 3 unrestricted numbers.
     */
    fun validateCart(
        cart: List<CartLineItem>,
        rulesMap: Map<String, NumberRuleEntity>
    ): RestrictedValidationResult {
        if (cart.isEmpty()) {
            return RestrictedValidationResult(false, "Agregue al menos un número al boleto.")
        }

        val restricted = cart.filter { rulesMap[it.number]?.isRestricted == true }
        val permitted = cart.filter { rulesMap[it.number]?.isRestricted != true }

        if (restricted.isEmpty()) {
            return RestrictedValidationResult(true, "Boleto válido (sin números restringidos).", "Estándar")
        }

        // Strict Prohibition of Standalone Restricted Sales
        if (permitted.isEmpty()) {
            return RestrictedValidationResult(
                false,
                "REGLA P0: Prohibido vender números restringidos solos. Ingrese primero números permitidos en el mismo boleto."
            )
        }

        // Strict Permitted-First Entry Sequence
        val firstIsRestricted = rulesMap[cart.first().number]?.isRestricted == true
        if (firstIsRestricted) {
            return RestrictedValidationResult(
                false,
                "REGLA P0 (Orden Obligatorio): Debe ingresar primero los números permitidos antes de agregar cualquier número restringido."
            )
        }

        val rCount = restricted.size
        val pCount = permitted.size

        return when (rCount) {
            1 -> {
                val rVal = restricted[0].amount
                if (rVal <= 10.0) {
                    // Rule (0): 1 restricted <= 10 -> at least 1 permitted with value >= rVal
                    val qualifying = permitted.count { it.amount + 1e-6 >= rVal }
                    if (pCount >= 1 && qualifying >= 1) {
                        RestrictedValidationResult(true, "Regla (0) cumplida: 1 restringido ≤10 + ≥1 permitido de valor ≥${formatNetMoneyNumber(rVal)}.", "Regla (0)")
                    } else {
                        RestrictedValidationResult(
                            false,
                            "Regla (0): 1 restringido ≤ C$10 requiere al menos 1 número permitido en el mismo boleto con valor ≥ ${formatNetMoneyNumber(rVal)}."
                        )
                    }
                } else {
                    // Rule (1): 1 restricted > 10 -> at least 2 permitted, EACH individually >= rVal
                    val qualifying = permitted.count { it.amount + 1e-6 >= rVal }
                    if (pCount >= 2 && qualifying >= 2) {
                        RestrictedValidationResult(true, "Regla (1) cumplida: 1 restringido >10 + ≥2 permitidos (c/u ≥${formatNetMoneyNumber(rVal)}).", "Regla (1)")
                    } else {
                        RestrictedValidationResult(
                            false,
                            "Regla (1): 1 restringido > C$10 requiere mínimo 2 permitidos donde CADA UNO tenga valor ≥ ${formatNetMoneyNumber(rVal)} (actuales calificados: $qualifying/2)."
                        )
                    }
                }
            }
            2 -> {
                val restrictedSum = restricted.sumOf { it.amount }
                val restrictedAvg = restrictedSum / 2.0
                // Rule (5): Allowed 5-number variant: 2 restricted (capped max 26) + 3 unrestricted
                if (cart.size == 5 && pCount == 3 && restrictedSum <= 26.0 + 1e-6) {
                    return RestrictedValidationResult(
                        true,
                        "Regla (5) cumplida: Variante de 5 números (2 restringidos ≤26 + 3 permitidos).",
                        "Regla (5)"
                    )
                }
                // Rule (2): 2 restricted -> 4 permitted, EACH individually >= average of the 2 restricted
                val qualifying = permitted.count { it.amount + 1e-6 >= restrictedAvg }
                if (pCount >= 4 && qualifying >= 4) {
                    RestrictedValidationResult(true, "Regla (2) cumplida: 2 restringidos + ≥4 permitidos (c/u ≥ prom. ${formatNetMoneyNumber(restrictedAvg)}).", "Regla (2)")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Regla (2): 2 restringidos requieren 4 permitidos con valor individual ≥ promedio (${formatNetMoneyNumber(restrictedAvg)}) [calificados: $qualifying/4], o variante Regla (5): 2 restringidos (suma ≤26) + 3 permitidos."
                    )
                }
            }
            3 -> {
                // Rule (3): 3 restricted -> 6 permitted (total 9+), EACH individually >= average of 3 restricted
                val avg = restricted.sumOf { it.amount } / 3.0
                val qualifying = permitted.count { it.amount + 1e-6 >= avg }
                if (pCount >= 6 && qualifying >= 6) {
                    RestrictedValidationResult(true, "Regla (3) cumplida: 3 restringidos + ≥6 permitidos (c/u ≥ prom. ${formatNetMoneyNumber(avg)}).", "Regla (3)")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Regla (3): 3 restringidos requieren 6 permitidos (9 números en boleto) donde CADA UNO sea ≥ promedio (${formatNetMoneyNumber(avg)}) [calificados: $qualifying/6]."
                    )
                }
            }
            4 -> {
                // Rule (4): 4 restricted -> 8 permitted (total 12+), EACH individually >= average of 4 restricted
                val avg = restricted.sumOf { it.amount } / 4.0
                val qualifying = permitted.count { it.amount + 1e-6 >= avg }
                if (pCount >= 8 && qualifying >= 8) {
                    RestrictedValidationResult(true, "Regla (4) cumplida: 4 restringidos + ≥8 permitidos (c/u ≥ prom. ${formatNetMoneyNumber(avg)}).", "Regla (4)")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Regla (4): 4 restringidos requieren 8 permitidos (12 números en boleto) donde CADA UNO sea ≥ promedio (${formatNetMoneyNumber(avg)}) [calificados: $qualifying/8]."
                    )
                }
            }
            else -> {
                val needed = rCount * 2
                val avg = restricted.sumOf { it.amount } / rCount.toDouble()
                val qualifying = permitted.count { it.amount + 1e-6 >= avg }
                if (pCount >= needed && qualifying >= needed) {
                    RestrictedValidationResult(true, "Proporción 2:1 cumplida ($rCount restringidos + $qualifying permitidos).", "Proporción 2:1")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Proporción P0: $rCount restringidos requieren mínimo $needed permitidos con valor individual ≥ promedio (${formatNetMoneyNumber(avg)})."
                    )
                }
            }
        }
    }

    /**
     * Checks if adding a candidate number right now is allowed under Permitted-First entry order.
     */
    fun canAddNumberNext(
        currentCart: List<CartLineItem>,
        candidateNumber: String,
        rulesMap: Map<String, NumberRuleEntity>
    ): Pair<Boolean, String?> {
        val isCandidateRestricted = rulesMap[candidateNumber]?.isRestricted == true
        if (!isCandidateRestricted) return true to null
        val hasPermittedAlready = currentCart.any { rulesMap[it.number]?.isRestricted != true }
        return if (!hasPermittedAlready) {
            false to "Bloqueo P0: El Nº $candidateNumber está RESTRINGIDO. Ingrese primero al menos un número permitido."
        } else {
            true to null
        }
    }

    /**
     * Pre-Invoice Entry Validator (runs BEFORE adding a number + amount to the POS cart):
     * Mirrors every validation enforced at checkout (`executeTicketSale`) so no invalid number
     * ever enters the invoice and the seller immediately receives the exact rejection reason:
     * 1. Draw/Booth availability & server cutoff time.
     * 2. Restricted Number Directives (Permitted-First + Rules 0–5 + Per-Buyer Restricted Limit).
     * 3. Single-ticket per-number limit (`booth.salesLimit`) & manual custom cap (`customCap`).
     * 4. Booth local per-draw prize cap (`booth.localSalesCapForDraw(draw.id)`).
     * 5. System-wide maximum shift risk/loss cap (`draw.maxTotalRiskCap`).
     */
    fun validateCandidateEntryForCart(
        currentCart: List<CartLineItem>,
        candidate: CartLineItem,
        draw: DrawEntity?,
        booth: BoothEntity?,
        rulesMap: Map<String, NumberRuleEntity>,
        existingDrawShiftTickets: List<TicketSaleEntity>,
        selectedCustomer: CustomerEntity? = null,
        globalOperationsPaused: Boolean = false,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RestrictedValidationResult {
        val cleanNum = candidate.number.filter(Char::isDigit).padStart(2, '0').takeLast(2)
        val amount = candidate.amount
        if (cleanNum.length != 2 || cleanNum.toIntOrNull() !in 0..99 || amount <= 0.0) {
            return RestrictedValidationResult(
                isValid = false,
                message = "Ingrese un número válido (00-99) y un monto mayor a C$ 0."
            )
        }
        if (globalOperationsPaused) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: operaciones globales pausadas por el Dueño."
            )
        }
        if (booth == null) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: no tienes un puesto asignado."
            )
        }
        if (booth.isSuspended) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: el puesto '${booth.name}' se encuentra suspendido."
            )
        }
        if (draw == null) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: seleccione un sorteo activo."
            )
        }
        if (draw.isClosed) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: el sorteo '${draw.name}' ya cerró."
            )
        }
        if (draw.isAutoBlocked) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: el sorteo '${draw.name}' está bloqueado automáticamente por límite máximo de riesgo."
            )
        }
        if (!isDrawSellingOpen(draw, serverNowMillis, timeZone)) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: el sorteo '${draw.name}' (cierre ${draw.cutoffTime}) superó la hora límite permitida."
            )
        }
        if (booth.permittedDrawIds.isNotEmpty() && draw.id !in booth.permittedDrawIds) {
            return RestrictedValidationResult(
                isValid = false,
                message = "No se puede agregar Nº $cleanNum: el puesto '${booth.name}' no está autorizado para vender en '${draw.name}'."
            )
        }

        val normalizedCandidate = CartLineItem(number = cleanNum, amount = amount)
        val candidateCart = currentCart + normalizedCandidate
        val regime = booth.salesRegimeEnum
        val isCandidateRestricted = rulesMap[cleanNum]?.isRestricted == true

        // 1. Restricted Number Directives (Permitted-First + Exact Rules 0–5 + Per-Buyer Limit)
        if (regime == SalesRegime.CONDITIONAL) {
            val (orderOk, orderErr) = canAddNumberNext(currentCart, cleanNum, rulesMap)
            if (!orderOk) {
                return RestrictedValidationResult(
                    isValid = false,
                    message = orderErr ?: "Bloqueo P0: El Nº $cleanNum está restringido. Ingrese primero números permitidos."
                )
            }

            val hasRestrictedInCandidateCart = isCandidateRestricted ||
                currentCart.any { rulesMap[it.number]?.isRestricted == true }
            if (hasRestrictedInCandidateCart) {
                val ruleResult = validateCart(candidateCart, rulesMap)
                if (!ruleResult.isValid) {
                    return RestrictedValidationResult(
                        isValid = false,
                        message = "Nº $cleanNum no agregado: ${ruleResult.message}"
                    )
                }
            }

            if (selectedCustomer != null && isCandidateRestricted) {
                val buyerPrevRestricted = existingDrawShiftTickets
                    .filter { !it.isVoided && it.customerId == selectedCustomer.id && rulesMap[it.number]?.isRestricted == true }
                    .sumOf { it.amount }
                val currentCartRestricted = currentCart
                    .filter { rulesMap[it.number]?.isRestricted == true }
                    .sumOf { it.amount }
                val projectedBuyerRestricted = buyerPrevRestricted + currentCartRestricted + amount
                if (projectedBuyerRestricted > draw.maxRestrictedPerBuyer + 0.0001) {
                    val available = (draw.maxRestrictedPerBuyer - (buyerPrevRestricted + currentCartRestricted)).coerceAtLeast(0.0)
                    return RestrictedValidationResult(
                        isValid = false,
                        message = "Nº $cleanNum no agregado: supera el límite por comprador (${selectedCustomer.uniqueCode}) en números restringidos (${formatNetCordobas(projectedBuyerRestricted)} / máx. ${formatNetCordobas(draw.maxRestrictedPerBuyer)}; disponible ${formatNetCordobas(available)})."
                    )
                }
            }
        }

        val safeMult = draw.payoutMultiplier.coerceAtLeast(1.0)
        val alreadyInCartForNum = currentCart.filter { it.number == cleanNum }.sumOf { it.amount }
        val projectedInTicket = alreadyInCartForNum + amount
        val existingTenantSoldForNum = existingDrawShiftTickets
            .filter { !it.isVoided && it.number == cleanNum }
            .sumOf { it.amount }
        val projectedTenantSoldForNum = existingTenantSoldForNum + projectedInTicket

        // 2. Single-Ticket Limit, Manual Custom Cap & Booth Local Shift Cap
        if (regime != SalesRegime.FREE_UNLIMITED) {
            if (projectedInTicket > booth.salesLimit + 0.0001) {
                val availableTicket = (booth.salesLimit - alreadyInCartForNum).coerceAtLeast(0.0)
                return RestrictedValidationResult(
                    isValid = false,
                    message = "Nº $cleanNum no agregado: excede el límite por número en un solo boleto en '${booth.name}' (${formatNetCordobas(projectedInTicket)} / máx. ${formatNetCordobas(booth.salesLimit)}; disponible ${formatNetCordobas(availableTicket)})."
                )
            }

            val customCap = rulesMap[cleanNum]?.customCap
            if (customCap != null && customCap > 0.0 && projectedTenantSoldForNum > customCap + 0.0001) {
                val availableCustom = (customCap - (existingTenantSoldForNum + alreadyInCartForNum)).coerceAtLeast(0.0)
                return RestrictedValidationResult(
                    isValid = false,
                    message = "Nº $cleanNum no agregado: excede el tope manual del turno (acumulado ${formatNetCordobas(projectedTenantSoldForNum)} / máx. ${formatNetCordobas(customCap)}; disponible ${formatNetCordobas(availableCustom)})."
                )
            }

            val localDrawPrizeCap = booth.localSalesCapForDraw(draw.id)
            val existingBoothSoldForNum = existingDrawShiftTickets
                .filter { !it.isVoided && it.boothId == booth.id && it.number == cleanNum }
                .sumOf { it.amount }
            val projectedBoothSoldForNum = existingBoothSoldForNum + projectedInTicket
            val projectedBoothEqPrize = projectedBoothSoldForNum * safeMult
            if (projectedBoothEqPrize > localDrawPrizeCap + 0.0001) {
                val maxLocalSale = localDrawPrizeCap / safeMult
                val availableLocalSale = (maxLocalSale - (existingBoothSoldForNum + alreadyInCartForNum)).coerceAtLeast(0.0)
                return RestrictedValidationResult(
                    isValid = false,
                    message = "Nº $cleanNum no agregado: excede el tope máximo local del puesto '${booth.name}' en '${draw.name}' (premio ${formatNetCordobas(projectedBoothEqPrize)} / tope ${formatNetCordobas(localDrawPrizeCap)}; disponible para este número: ${formatNetCordobas(availableLocalSale)})."
                )
            }
        }

        // 3. System-Wide Maximum Shift Risk/Loss Cap (applies to ALL booth regimes)
        val projectedShiftEqPrize = projectedTenantSoldForNum * safeMult
        if (projectedShiftEqPrize > draw.maxTotalRiskCap + 0.0001) {
            val maxShiftSale = draw.maxTotalRiskCap / safeMult
            val availableShiftSale = (maxShiftSale - (existingTenantSoldForNum + alreadyInCartForNum)).coerceAtLeast(0.0)
            return RestrictedValidationResult(
                isValid = false,
                message = "Nº $cleanNum no agregado: excede el tope máximo del turno en '${draw.name}' (premio acumulado ${formatNetCordobas(projectedShiftEqPrize)} / tope ${formatNetCordobas(draw.maxTotalRiskCap)}; disponible para este número: ${formatNetCordobas(availableShiftSale)})."
            )
        }

        return RestrictedValidationResult(
            isValid = true,
            message = "Nº $cleanNum válido para agregar a la factura."
        )
    }

    /**
     * Sequentially validates and filters a batch of candidate entries (single, comma list, range, voice, or QR),
     * adding ONLY entries that pass all shift caps and restricted number directives and reporting exact reasons
     * for every rejected number.
     */
    fun filterAndValidateEntriesForCart(
        currentCart: List<CartLineItem>,
        candidates: List<CartLineItem>,
        draw: DrawEntity?,
        booth: BoothEntity?,
        rulesMap: Map<String, NumberRuleEntity>,
        existingDrawShiftTickets: List<TicketSaleEntity>,
        selectedCustomer: CustomerEntity? = null,
        globalOperationsPaused: Boolean = false,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): CartEntryBatchValidationResult {
        var workingCart = currentCart
        val added = mutableListOf<CartLineItem>()
        val rejected = mutableListOf<CartEntryRejection>()

        for (candidate in candidates) {
            val cleanNum = candidate.number.filter(Char::isDigit).padStart(2, '0').takeLast(2)
            val check = validateCandidateEntryForCart(
                currentCart = workingCart,
                candidate = candidate.copy(number = cleanNum),
                draw = draw,
                booth = booth,
                rulesMap = rulesMap,
                existingDrawShiftTickets = existingDrawShiftTickets,
                selectedCustomer = selectedCustomer,
                globalOperationsPaused = globalOperationsPaused,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            if (check.isValid) {
                val acceptedItem = CartLineItem(number = cleanNum, amount = candidate.amount)
                workingCart = workingCart + acceptedItem
                added.add(acceptedItem)
            } else {
                rejected.add(
                    CartEntryRejection(
                        number = cleanNum,
                        amount = candidate.amount,
                        reason = check.message
                    )
                )
            }
        }

        return CartEntryBatchValidationResult(
            updatedCart = workingCart,
            addedItems = added,
            rejectedItems = rejected
        )
    }

    /**
     * Parses rapid multi-number input supporting individual comma/space lists and sequential ranges:
     * Examples: "10-15" -> [10,11,12,13,14,15]; "05, 14, 22" -> [05,14,22]; "01-03, 50" -> [01,02,03,50]
     */
    fun parseQuickEntryNumbers(rawInput: String): List<String> {
        val tokens = rawInput.split(",", ";", " ").map { it.trim() }.filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        for (tok in tokens) {
            if (tok.contains("-") || tok.contains("al", ignoreCase = true)) {
                val parts = tok.split("-", "al", "AL").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
                if (parts.size == 2) {
                    val start = parts[0].coerceIn(0, 99)
                    val end = parts[1].coerceIn(0, 99)
                    val range = if (start <= end) start..end else end..start
                    for (n in range) {
                        result.add("%02d".format(n))
                    }
                }
            } else {
                val n = tok.filter(Char::isDigit).toIntOrNull()
                if (n != null && n in 0..99) {
                    result.add("%02d".format(n))
                }
            }
        }
        return result.take(100) // supports full 00-99 range burst
    }

    /**
     * Parses spoken voice command text into CartLineItems:
     * Supports patterns like: "15 con 20", "42 de 10", "10 al 15 con 5", "05 14 22 con 10", or single "25".
     */
    fun parseVoiceTicketCommand(spoken: String, defaultAmount: Double): List<CartLineItem> {
        val normalized = spoken.lowercase()
            .replace("córdobas", "")
            .replace("cordobas", "")
            .replace("dólares", "")
            .replace("dolares", "")
            .replace("pesos", "")
            .replace("número", "")
            .replace("numero", "")
            .replace("al", "-")
            .replace("hasta", "-")
            .trim()

        val items = mutableListOf<CartLineItem>()
        // Split clauses by "y" or ","
        val clauses = normalized.split(",", " y ", ";").map { it.trim() }.filter { it.isNotBlank() }
        val pairRegex = Regex("""(\d{1,2}(?:\s*-\s*\d{1,2})?)\s*(?:con|de|por|a)\s*(\d+(?:\.\d+)?)""")

        for (clause in clauses) {
            val match = pairRegex.find(clause)
            if (match != null) {
                val numPart = match.groupValues[1].replace(" ", "")
                val amt = match.groupValues[2].toDoubleOrNull() ?: defaultAmount
                val nums = parseQuickEntryNumbers(numPart)
                nums.forEach { items.add(CartLineItem(it, amt)) }
            } else {
                val nums = parseQuickEntryNumbers(clause)
                nums.forEach { items.add(CartLineItem(it, defaultAmount)) }
            }
        }
        return items
    }

    /**
     * Parses draw cutoff time supporting 24-hour ("11:00", "15:30", "23:30")
     * and 12-hour AM/PM ("11:00 AM", "3:00 PM", "12:00 PM") formats.
     */
    fun parseCutoffHourMinute(cutoffTime: String): Pair<Int, Int>? {
        val raw = cutoffTime.trim().uppercase()
        if (raw.isBlank()) return null
        val isPm = raw.contains("PM") || raw.contains("P.M")
        val isAm = raw.contains("AM") || raw.contains("A.M")
        val cleaned = raw
            .replace("A.M.", "")
            .replace("P.M.", "")
            .replace("A.M", "")
            .replace("P.M", "")
            .replace("AM", "")
            .replace("PM", "")
            .trim()
        val parts = cleaned.split(":")
        var cutH = parts.getOrNull(0)?.filter(Char::isDigit)?.toIntOrNull() ?: return null
        val cutM = parts.getOrNull(1)?.filter(Char::isDigit)?.toIntOrNull() ?: 0
        if (cutM !in 0..59) return null
        if (isPm && cutH in 1..11) {
            cutH += 12
        } else if (isAm && cutH == 12) {
            cutH = 0
        }
        if (cutH !in 0..23) return null
        return cutH to cutM
    }

    /**
     * Sorts draws strictly by cutoff hour in ascending order (earliest to latest),
     * with a deterministic alphabetical tie-breaker by draw name.
     */
    fun sortDrawsByCutoffAscending(draws: List<DrawEntity>): List<DrawEntity> {
        return draws.sortedWith(
            compareBy<DrawEntity>(
                { draw ->
                    val hm = parseCutoffHourMinute(draw.cutoffTime)
                    if (hm != null) hm.first * 60 + hm.second else Int.MAX_VALUE
                },
                { it.name.lowercase() }
            )
        )
    }

    /**
     * Returns remaining minutes until the draw's configured cutoff time (HH:mm),
     * or negative if the authoritative clock has already passed cutoff.
     */
    fun remainingMinutesUntilCutoff(
        draw: DrawEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int? {
        val (cutH, cutM) = parseCutoffHourMinute(draw.cutoffTime) ?: return null
        val cutMinutes = cutH * 60 + cutM
        val now = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return cutMinutes - nowMinutes
    }

    /**
     * Returns exact remaining milliseconds until the draw's configured cutoff time (HH:mm:00)
     * based on the provided authoritative server time [serverNowMillis] in [timeZone].
     * Returns 0L if the draw is manually closed or auto-blocked, or a negative value once cutoff has passed.
     */
    fun remainingMillisUntilCutoff(
        draw: DrawEntity,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (draw.isClosed || draw.isAutoBlocked) return 0L
        val (cutH, cutM) = parseCutoffHourMinute(draw.cutoffTime) ?: return null

        val cutoffCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            set(Calendar.HOUR_OF_DAY, cutH)
            set(Calendar.MINUTE, cutM)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cutoffCal.timeInMillis - serverNowMillis
    }

    /**
     * Returns true when the current authoritative time is strictly greater than the draw's cutoff time.
     */
    fun isPastCutoffTime(
        draw: DrawEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val remainingMs = remainingMillisUntilCutoff(draw, nowMillis, timeZone) ?: return false
        return remainingMs <= 0L
    }

    /**
     * Formats a remaining duration in milliseconds into a crisp HH:mm:ss countdown string.
     */
    fun formatCountdownHms(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "00:00:00"
        val totalSeconds = remainingMillis / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }

    /**
     * Formats the authoritative server epoch time into HH:mm:ss in [timeZone].
     */
    fun formatClockHms(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        return "%02d:%02d:%02d".format(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            cal.get(Calendar.SECOND)
        )
    }

    /**
     * Computes live draw status (Active Green / Closing Soon Amber / Closed Red) based on cutoff HH:mm.
     * Automatically revokes/locks sales as soon as the authoritative clock passes cutoffTime.
     */
    fun computeDrawLiveStatus(
        draw: DrawEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DrawLiveStatus {
        if (draw.isClosed || draw.isAutoBlocked) return DrawLiveStatus.CLOSED
        val remainingMs = remainingMillisUntilCutoff(draw, nowMillis, timeZone) ?: return DrawLiveStatus.ACTIVE
        return when {
            remainingMs <= 0L -> DrawLiveStatus.CLOSED
            remainingMs <= 30L * 60L * 1000L -> DrawLiveStatus.CLOSING_SOON
            else -> DrawLiveStatus.ACTIVE
        }
    }

    fun isDrawSellingOpen(
        draw: DrawEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        return computeDrawLiveStatus(draw, nowMillis, timeZone) != DrawLiveStatus.CLOSED
    }

    /**
     * Selects the active draw whose closing/cutoff time is closest to expiring right now.
     */
    fun selectNearestClosingActiveDraw(
        draws: List<DrawEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DrawEntity? {
        return draws
            .filter { isDrawSellingOpen(it, nowMillis, timeZone) }
            .minByOrNull { remainingMillisUntilCutoff(it, nowMillis, timeZone) ?: Long.MAX_VALUE }
    }

    /**
     * Mandatory shift-end numbering matrix preload lead time:
     * Load the 00–99 numbering matrix 1 minute (60,000 ms) BEFORE the draw finishes.
     */
    const val SHIFT_MATRIX_PRELOAD_LEAD_MS: Long = 60_000L

    /**
     * Strict internet-server-time rule for draw finalization:
     * A draw can ONLY be finalized by cutoff time when verified internet server time
     * ([ServerClockState.strictOnlineServerMillis]) is available and has reached or passed
     * `draw.cutoffTime` in the authoritative timezone. Local device time is NEVER used to
     * finalize a draw. Explicit administrative closures (`isClosed`, `isAutoBlocked`, or
     * `winningNumber != null`) remain honored regardless of clock sync state.
     */
    fun isDrawFinalizedByServerTime(
        draw: DrawEntity,
        serverClock: ServerClockState,
        nowElapsedRealtimeMs: Long = ServerClockState.safeElapsedRealtime()
    ): Boolean {
        if (draw.isClosed || draw.isAutoBlocked || !draw.winningNumber.isNullOrBlank()) return true
        val verifiedServerNow = serverClock.strictOnlineServerMillis(nowElapsedRealtimeMs) ?: return false
        return !isDrawSellingOpen(draw, verifiedServerNow, serverClock.authoritativeTimeZone())
    }

    /**
     * Returns true when [draw] has reached the shift-end numbering matrix loading threshold:
     * 1 minute ([preloadLeadMs]) before the draw's cutoff time, or once closed/auto-blocked/winner declared.
     */
    fun isDrawReadyForShiftMatrixLoad(
        draw: DrawEntity,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        preloadLeadMs: Long = SHIFT_MATRIX_PRELOAD_LEAD_MS
    ): Boolean {
        if (draw.isClosed || draw.isAutoBlocked || !draw.winningNumber.isNullOrBlank()) return true
        val remainingMs = remainingMillisUntilCutoff(draw, serverNowMillis, timeZone) ?: return false
        return remainingMs <= preloadLeadMs
    }

    /**
     * Returns true when an active draw is currently inside the active pre-finish matrix loading window
     * (`0 <= remainingMs <= preloadLeadMs`, i.e., within the last 1 minute before closing).
     */
    fun isDrawInShiftMatrixPreloadWindow(
        draw: DrawEntity,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        preloadLeadMs: Long = SHIFT_MATRIX_PRELOAD_LEAD_MS
    ): Boolean {
        if (draw.isClosed || draw.isAutoBlocked || !draw.winningNumber.isNullOrBlank()) return false
        val remainingMs = remainingMillisUntilCutoff(draw, serverNowMillis, timeZone) ?: return false
        return remainingMs in 0L..preloadLeadMs
    }

    /**
     * Strict internet-server-time rule for loading the shift-end 00–99 numbering matrix:
     * Returns true once verified internet server time is within 1 minute ([preloadLeadMs]) before
     * `draw.cutoffTime` (or past cutoff / closed / auto-blocked / winner declared).
     * Local device time is NEVER used to trigger matrix loading.
     */
    fun isDrawReadyForShiftMatrixLoadByServerTime(
        draw: DrawEntity,
        serverClock: ServerClockState,
        nowElapsedRealtimeMs: Long = ServerClockState.safeElapsedRealtime(),
        preloadLeadMs: Long = SHIFT_MATRIX_PRELOAD_LEAD_MS
    ): Boolean {
        if (draw.isClosed || draw.isAutoBlocked || !draw.winningNumber.isNullOrBlank()) return true
        val verifiedServerNow = serverClock.strictOnlineServerMillis(nowElapsedRealtimeMs) ?: return false
        return isDrawReadyForShiftMatrixLoad(
            draw = draw,
            serverNowMillis = verifiedServerNow,
            timeZone = serverClock.authoritativeTimeZone(),
            preloadLeadMs = preloadLeadMs
        )
    }

    /**
     * Evaluates a draw's live status strictly against verified internet server time.
     * If internet server time has not yet been verified, never closes the draw using the local device clock.
     */
    fun computeDrawLiveStatusWithServerClock(
        draw: DrawEntity,
        serverClock: ServerClockState,
        nowElapsedRealtimeMs: Long = ServerClockState.safeElapsedRealtime()
    ): DrawLiveStatus {
        if (draw.isClosed || draw.isAutoBlocked) return DrawLiveStatus.CLOSED
        val verifiedServerNow = serverClock.strictOnlineServerMillis(nowElapsedRealtimeMs)
            ?: return DrawLiveStatus.ACTIVE
        return computeDrawLiveStatus(draw, verifiedServerNow, serverClock.authoritativeTimeZone())
    }

    /**
     * Returns true while the draw is open according to verified internet server time
     * (never closing a draw based on the local device clock).
     */
    fun isDrawSellingOpenByServerClock(
        draw: DrawEntity,
        serverClock: ServerClockState,
        nowElapsedRealtimeMs: Long = ServerClockState.safeElapsedRealtime()
    ): Boolean {
        return computeDrawLiveStatusWithServerClock(draw, serverClock, nowElapsedRealtimeMs) != DrawLiveStatus.CLOSED
    }

    /**
     * Selects the nearest closing active draw strictly using verified internet server time.
     * When internet time is not yet verified, avoids falsely closing draws based on the local clock.
     */
    fun selectNearestClosingActiveDrawByServerClock(
        draws: List<DrawEntity>,
        serverClock: ServerClockState,
        nowElapsedRealtimeMs: Long = ServerClockState.safeElapsedRealtime()
    ): DrawEntity? {
        val verifiedServerNow = serverClock.strictOnlineServerMillis(nowElapsedRealtimeMs)
        val tz = serverClock.authoritativeTimeZone()
        return if (verifiedServerNow != null) {
            selectNearestClosingActiveDraw(draws, verifiedServerNow, tz)
        } else {
            sortDrawsByCutoffAscending(draws.filter { !it.isClosed && !it.isAutoBlocked && it.winningNumber.isNullOrBlank() })
                .firstOrNull()
        }
    }
}
