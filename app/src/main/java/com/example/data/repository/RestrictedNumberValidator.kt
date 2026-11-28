package com.example.data.repository

import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class RestrictedValidationResult(
    val isValid: Boolean,
    val message: String,
    val appliedRuleLabel: String = ""
)

enum class DrawLiveStatus(val labelEs: String) {
    ACTIVE("Activo • Ventas Abiertas"),
    CLOSING_SOON("Por Cerrar (<15% tiempo)"),
    CLOSED("Cerrado / Bloqueado")
}

object RestrictedNumberValidator {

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
                        RestrictedValidationResult(true, "Regla (0) cumplida: 1 restringido ≤10 + ≥1 permitido de valor ≥${"%.2f".format(rVal)}.", "Regla (0)")
                    } else {
                        RestrictedValidationResult(
                            false,
                            "Regla (0): 1 restringido ≤ C$10 requiere al menos 1 número permitido en el mismo boleto con valor ≥ ${"%.2f".format(rVal)}."
                        )
                    }
                } else {
                    // Rule (1): 1 restricted > 10 -> at least 2 permitted, EACH individually >= rVal
                    val qualifying = permitted.count { it.amount + 1e-6 >= rVal }
                    if (pCount >= 2 && qualifying >= 2) {
                        RestrictedValidationResult(true, "Regla (1) cumplida: 1 restringido >10 + ≥2 permitidos (c/u ≥${"%.2f".format(rVal)}).", "Regla (1)")
                    } else {
                        RestrictedValidationResult(
                            false,
                            "Regla (1): 1 restringido > C$10 requiere mínimo 2 permitidos donde CADA UNO tenga valor ≥ ${"%.2f".format(rVal)} (actuales calificados: $qualifying/2)."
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
                    RestrictedValidationResult(true, "Regla (2) cumplida: 2 restringidos + ≥4 permitidos (c/u ≥ prom. ${"%.2f".format(restrictedAvg)}).", "Regla (2)")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Regla (2): 2 restringidos requieren 4 permitidos con valor individual ≥ promedio (${"%.2f".format(restrictedAvg)}) [calificados: $qualifying/4], o variante Regla (5): 2 restringidos (suma ≤26) + 3 permitidos."
                    )
                }
            }
            3 -> {
                // Rule (3): 3 restricted -> 6 permitted (total 9+), EACH individually >= average of 3 restricted
                val avg = restricted.sumOf { it.amount } / 3.0
                val qualifying = permitted.count { it.amount + 1e-6 >= avg }
                if (pCount >= 6 && qualifying >= 6) {
                    RestrictedValidationResult(true, "Regla (3) cumplida: 3 restringidos + ≥6 permitidos (c/u ≥ prom. ${"%.2f".format(avg)}).", "Regla (3)")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Regla (3): 3 restringidos requieren 6 permitidos (9 números en boleto) donde CADA UNO sea ≥ promedio (${"%.2f".format(avg)}) [calificados: $qualifying/6]."
                    )
                }
            }
            4 -> {
                // Rule (4): 4 restricted -> 8 permitted (total 12+), EACH individually >= average of 4 restricted
                val avg = restricted.sumOf { it.amount } / 4.0
                val qualifying = permitted.count { it.amount + 1e-6 >= avg }
                if (pCount >= 8 && qualifying >= 8) {
                    RestrictedValidationResult(true, "Regla (4) cumplida: 4 restringidos + ≥8 permitidos (c/u ≥ prom. ${"%.2f".format(avg)}).", "Regla (4)")
                } else {
                    RestrictedValidationResult(
                        false,
                        "Regla (4): 4 restringidos requieren 8 permitidos (12 números en boleto) donde CADA UNO sea ≥ promedio (${"%.2f".format(avg)}) [calificados: $qualifying/8]."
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
                        "Proporción P0: $rCount restringidos requieren mínimo $needed permitidos con valor individual ≥ promedio (${"%.2f".format(avg)})."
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
        return result.take(50) // safety cap per single rapid burst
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
}
