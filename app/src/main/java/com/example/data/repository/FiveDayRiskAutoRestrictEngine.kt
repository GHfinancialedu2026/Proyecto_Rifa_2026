package com.example.data.repository

import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import com.example.data.local.TicketSaleEntity
import com.example.security.SecurityConstants
import java.util.Calendar
import java.util.TimeZone

/**
 * Single daily 00-99 matrix for a specific internal draw and calendar date,
 * aggregating equivalent prize (`amount * payoutMultiplier`) across ALL internal booths.
 */
data class DailyDrawNumberMatrix(
    val drawId: String,
    val dateKey: String,
    val prizeByNumber: Map<String, Double>,
    val amountByNumber: Map<String, Double>
)

/**
 * 5-day financial risk statistics for a single number (00-99) within a specific internal draw.
 */
data class NumberFiveDayPrizeStat(
    val drawId: String,
    val drawName: String,
    val number: String,
    val matricesWithSales: Int,
    val totalPrize5Days: Double,
    val averagePrize5Days: Double,
    val totalSoldAmount5Days: Double,
    val dailyPrizesByDateKey: Map<String, Double>
)

/**
 * Complete 5-day financial risk evaluation for one internal draw, containing the 5 daily matrices,
 * all numbers that appeared across all 5 matrices, and the Top 2 highest-average-prize numbers
 * eligible to be marked automatically as restricted for that draw.
 */
data class DrawFiveDayRiskEvaluation(
    val drawId: String,
    val drawName: String,
    val cutoffTime: String,
    val windowDateKeys: List<String>,
    val dailyMatrices: List<DailyDrawNumberMatrix>,
    val qualifyingStats: List<NumberFiveDayPrizeStat>,
    val topTwoAutoRestricted: List<NumberFiveDayPrizeStat>
)

/**
 * Deterministic reconciliation output for one internal draw:
 * - Never exceeds 2 system-auto-restricted numbers (`SOURCE_SYSTEM`) per draw
 * - Always preserves Owner/Management manually restricted numbers (`SOURCE_OWNER`)
 * - Reverts prior system-auto-restricted numbers back to normal when new Top 2 favorites emerge
 */
data class DrawAutoRestrictionReconciliation(
    val drawId: String,
    val rulesToUpsert: List<NumberRuleEntity>,
    val revertedToNormalNumbers: List<String>,
    val activeSystemAutoNumbers: List<String>,
    val preservedOwnerNumbers: List<String>
)

/**
 * Financial Risk Management & Prevention Engine:
 *
 * Triggered daily right after the system automatically generates the day's draws:
 * 1. Groups every number (00-99) of each internal-system draw across ALL internal booths
 *    and builds 5 daily matrices covering the last 5 completed days (`D-5 .. D-1`).
 *    Each matrix cell sums equivalent prize sold (`ticket.amount * draw.payoutMultiplier`).
 * 2. Identifies numbers that have recorded sales across the 5 daily matrices of the same draw
 *    in the last 5 days (`matricesWithSales >= 5`).
 * 3. Computes the 5-day average equivalent prize (`totalPrize5Days / 5.0`) for each qualifying
 *    number in each draw.
 * 4. Selects strictly the Top 2 numbers with the highest general average prize for each draw and
 *    marks them automatically as restricted (`isRestricted = true, restrictionSource = "SYSTEM"`)
 *    strictly for that draw.
 * 5. Enforces a hard cap of MAX 2 system-auto-restricted numbers per draw:
 *    - Any numbers restricted manually by the Owner (`restrictionSource = "OWNER"`) are preserved.
 *    - Whenever today's Top 2 differ from yesterday's system-auto-restricted numbers, yesterday's
 *      system-auto-restricted numbers are reverted to normal and replaced by the new Top 2.
 */
object FiveDayRiskAutoRestrictEngine {

    const val WINDOW_DAYS: Int = 5
    const val MIN_MATRICES_WITH_SALES: Int = 5
    const val TOP_RESTRICTED_COUNT: Int = 2

    fun isDailyEvaluationDue(
        lastValidatedDayKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        return lastValidatedDayKey.trim() != todayKey
    }

    /**
     * Returns the 5 prior calendar day descriptors `(dateKey, startOfDayMillis)` in ascending order
     * `[D-5, D-4, D-3, D-2, D-1]` relative to [referenceServerMillis].
     */
    fun lastFiveDaysWindow(
        referenceServerMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<String, Long>> {
        val todayStart = DailyDrawRegistryBuilder.startOfDayMillis(referenceServerMillis, timeZone)
        return (WINDOW_DAYS downTo 1).map { daysBack ->
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -daysBack)
            }
            val startMs = DailyDrawRegistryBuilder.startOfDayMillis(cal.timeInMillis, timeZone)
            val key = DailyDrawRegistryBuilder.dayKeyOf(startMs, timeZone)
            key to startMs
        }
    }

    fun cutoffMillisForDate(
        dayStartMillis: Long,
        cutoffTime: String?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (cutoffTime.isNullOrBlank()) return null
        val hm = RestrictedNumberValidator.parseCutoffHourMinute(cutoffTime) ?: return null
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = dayStartMillis
            set(Calendar.HOUR_OF_DAY, hm.first)
            set(Calendar.MINUTE, hm.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun evaluateInternalDraws(
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<DrawFiveDayRiskEvaluation> {
        val internalDraws = draws.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL }
        if (internalDraws.isEmpty()) return emptyList()

        val windowDays = lastFiveDaysWindow(serverNowMillis, timeZone)
        val windowKeySet = windowDays.map { it.first }.toSet()

        // Filter strictly to finalized, non-voided internal-system tickets inside the 5-day window
        val eligibleTicketsByDrawAndDay = tickets
            .asSequence()
            .filter { t ->
                t.tenantId == SecurityConstants.TENANT_INTERNAL &&
                    !t.isVoided &&
                    !t.isPosDraft &&
                    t.amount > 0.0
            }
            .mapNotNull { t ->
                val dayKey = DailyDrawRegistryBuilder.dayKeyOf(t.createdAt, timeZone)
                if (dayKey in windowKeySet) Triple(t.drawId, dayKey, t) else null
            }
            .groupBy(
                keySelector = { it.first to it.second },
                valueTransform = { it.third }
            )

        return internalDraws.map { draw ->
            val safeMultiplier = draw.payoutMultiplier.coerceAtLeast(1.0)
            val dailyMatrices = windowDays.map { (dateKey, dayStartMs) ->
                val cutoffMs = cutoffMillisForDate(dayStartMs, draw.cutoffTime, timeZone)
                val dayTickets = eligibleTicketsByDrawAndDay[draw.id to dateKey].orEmpty()
                    .filter { t -> cutoffMs == null || t.createdAt <= cutoffMs }

                val amountByNum = LinkedHashMap<String, Double>()
                val prizeByNum = LinkedHashMap<String, Double>()
                for (ticket in dayTickets) {
                    val normalizedNum = ticket.number.trim().padStart(2, '0')
                    val prevAmt = amountByNum[normalizedNum] ?: 0.0
                    val nextAmt = prevAmt + ticket.amount
                    amountByNum[normalizedNum] = nextAmt
                    prizeByNum[normalizedNum] = nextAmt * safeMultiplier
                }
                DailyDrawNumberMatrix(
                    drawId = draw.id,
                    dateKey = dateKey,
                    prizeByNumber = prizeByNum,
                    amountByNumber = amountByNum
                )
            }

            val allObservedNumbers = dailyMatrices
                .flatMap { it.prizeByNumber.keys }
                .distinct()
                .sorted()

            val qualifyingStats = allObservedNumbers.mapNotNull { num ->
                var matricesWithSales = 0
                var totalPrize = 0.0
                var totalAmount = 0.0
                val dailyBreakdown = LinkedHashMap<String, Double>(WINDOW_DAYS)

                for (matrix in dailyMatrices) {
                    val dayPrize = matrix.prizeByNumber[num] ?: 0.0
                    val dayAmt = matrix.amountByNumber[num] ?: 0.0
                    dailyBreakdown[matrix.dateKey] = dayPrize
                    if (dayPrize > 0.0) {
                        matricesWithSales++
                        totalPrize += dayPrize
                        totalAmount += dayAmt
                    }
                }

                if (matricesWithSales < MIN_MATRICES_WITH_SALES) {
                    null
                } else {
                    NumberFiveDayPrizeStat(
                        drawId = draw.id,
                        drawName = draw.name,
                        number = num,
                        matricesWithSales = matricesWithSales,
                        totalPrize5Days = totalPrize,
                        averagePrize5Days = totalPrize / WINDOW_DAYS.toDouble(),
                        totalSoldAmount5Days = totalAmount,
                        dailyPrizesByDateKey = dailyBreakdown
                    )
                }
            }.sortedWith(
                compareByDescending<NumberFiveDayPrizeStat> { it.averagePrize5Days }
                    .thenByDescending { it.totalPrize5Days }
                    .thenBy { it.number }
            )

            DrawFiveDayRiskEvaluation(
                drawId = draw.id,
                drawName = draw.name,
                cutoffTime = draw.cutoffTime,
                windowDateKeys = windowDays.map { it.first },
                dailyMatrices = dailyMatrices,
                qualifyingStats = qualifyingStats,
                topTwoAutoRestricted = qualifyingStats.take(TOP_RESTRICTED_COUNT)
            )
        }
    }

    /**
     * Reconciles a single internal draw's `NumberRuleEntity` rows against today's Top 2 evaluation:
     * - Preserves all Owner-restricted numbers (`restrictionSource == SOURCE_OWNER`).
     * - Guarantees at most 2 system-auto-restricted numbers (`SOURCE_SYSTEM`) per draw.
     * - Reverts previous system-auto-restricted numbers to normal (`isRestricted = false`, `SOURCE_NONE`)
     *   whenever today's Top 2 favorites replace them.
     */
    fun reconcileDailyRulesForDraw(
        evaluation: DrawFiveDayRiskEvaluation,
        existingDrawRules: List<NumberRuleEntity>,
        previousAutoNumbers: Set<String> = emptySet()
    ): DrawAutoRestrictionReconciliation {
        val rulesByNum = existingDrawRules
            .filter { it.drawId == evaluation.drawId }
            .associateBy { it.number.trim().padStart(2, '0') }

        val normalizedPrevAuto = previousAutoNumbers.map { it.trim().padStart(2, '0') }.toSet()

        val currentSystemNumbers = rulesByNum.entries
            .filter { (num, rule) ->
                rule.isRestricted && (
                    rule.restrictionSource == NumberRuleEntity.SOURCE_SYSTEM ||
                        (rule.restrictionSource.isBlank() && num in normalizedPrevAuto)
                    )
            }
            .map { it.key }
            .toSet()

        val ownerRestrictedNumbers = rulesByNum.entries
            .filter { (num, rule) -> rule.isRestricted && num !in currentSystemNumbers }
            .map { it.key }
            .toSet()

        // Strictly cap today's top candidates to 2 per draw
        val desiredTopTwo = evaluation.topTwoAutoRestricted
            .map { it.number.trim().padStart(2, '0') }
            .distinct()
            .take(TOP_RESTRICTED_COUNT)

        // Numbers in desiredTopTwo that are NOT already owned by the Owner become system-auto-restricted (max 2)
        val targetSystemNumbers = desiredTopTwo
            .filter { it !in ownerRestrictedNumbers }
            .take(TOP_RESTRICTED_COUNT)
        val targetSystemSet = targetSystemNumbers.toSet()

        val rulesToUpsert = mutableListOf<NumberRuleEntity>()
        val revertedToNormal = mutableListOf<String>()

        // 1. Revert any prior system-auto-restricted number not in today's Top 2 back to normal
        (currentSystemNumbers - targetSystemSet).sorted().forEach { oldNum ->
            val existing = rulesByNum[oldNum]
            if (existing != null) {
                rulesToUpsert.add(
                    existing.copy(
                        isRestricted = false,
                        restrictionSource = NumberRuleEntity.SOURCE_NONE
                    )
                )
                revertedToNormal.add(oldNum)
            }
        }

        // 2. Ensure today's Top 2 system numbers are marked restricted with SOURCE_SYSTEM
        targetSystemNumbers.forEach { num ->
            val existing = rulesByNum[num]
            if (existing == null || !existing.isRestricted || existing.restrictionSource != NumberRuleEntity.SOURCE_SYSTEM) {
                rulesToUpsert.add(
                    NumberRuleEntity(
                        drawId = evaluation.drawId,
                        tenantId = SecurityConstants.TENANT_INTERNAL,
                        number = num,
                        isRestricted = true,
                        customCap = existing?.customCap,
                        restrictionSource = NumberRuleEntity.SOURCE_SYSTEM
                    )
                )
            }
        }

        return DrawAutoRestrictionReconciliation(
            drawId = evaluation.drawId,
            rulesToUpsert = rulesToUpsert,
            revertedToNormalNumbers = revertedToNormal,
            activeSystemAutoNumbers = targetSystemNumbers,
            preservedOwnerNumbers = ownerRestrictedNumbers.sorted()
        )
    }

    fun encodeAutoRestrictedPairs(pairs: Set<Pair<String, String>>): String {
        return pairs
            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
            .sortedWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })
            .joinToString(";") { (drawId, num) ->
                "${drawId.replace(";", "").replace("|", "")}|${num.trim().padStart(2, '0')}"
            }
    }

    fun decodeAutoRestrictedPairs(raw: String): Set<Pair<String, String>> {
        if (raw.isBlank()) return emptySet()
        return raw.split(";")
            .mapNotNull { entry ->
                val idx = entry.lastIndexOf('|')
                if (idx <= 0 || idx >= entry.length - 1) return@mapNotNull null
                val drawId = entry.substring(0, idx).trim()
                val num = entry.substring(idx + 1).trim().padStart(2, '0')
                if (drawId.isNotEmpty() && num.isNotEmpty()) drawId to num else null
            }
            .toSet()
    }
}
