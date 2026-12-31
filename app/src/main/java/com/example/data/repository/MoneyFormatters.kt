package com.example.data.repository

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Formats a monetary quantity as a clean whole number without decimals (e.g., `1,250`),
 * rounding to the nearest unit.
 */
fun formatNetMoneyNumber(amount: Double): String {
    if (!amount.isFinite()) return "0"
    val rounded = amount.roundToLong()
    return if (rounded == 0L) "0" else "%,d".format(Locale.US, rounded)
}

/**
 * Formats a Córdoba monetary amount as a clean net integer without decimals (e.g., `C$ 1,250` or `-C$ 350`).
 */
fun formatNetCordobas(amount: Double): String = formatNetCurrency("C$", amount)

/**
 * Formats any currency amount with [symbol] as a clean net integer without decimals (e.g., `C$ 1,250`, `-C$ 350`).
 */
fun formatNetCurrency(symbol: String, amount: Double): String {
    if (!amount.isFinite()) return "$symbol 0"
    val rounded = amount.roundToLong()
    return when {
        rounded < 0L -> "-$symbol ${"%,d".format(Locale.US, abs(rounded))}"
        else -> "$symbol ${"%,d".format(Locale.US, rounded)}"
    }
}
