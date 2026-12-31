package com.example.data.repository

import com.example.data.local.BoothEntity
import com.example.data.local.CapMode
import com.example.data.local.DrawEntity
import com.example.data.local.FinishedDrawRecordEntity
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round

/**
 * Pure calculator implementing the General Dynamic Maximum Prize Cap rule (`CapMode.DYNAMIC`):
 * - For each local draw enabled on a booth (`CapMode.DYNAMIC`), finds the finished draws
 *   belonging to that booth with the same draw name (case-insensitive), grouped per draw date.
 * - Takes the last 3 finished sales of each draw (most recent first) and computes their average.
 * - Automatically assigns the maximum prize cap according to the 9-tier sales average schedule:
 *   - avg < 1,000          -> C$ 5,000
 *   - 1,000 <= avg < 1,500 -> C$ 6,500
 *   - 1,500 <= avg < 2,000 -> C$ 8,500
 *   - 2,000 <= avg < 2,500 -> C$ 9,000
 *   - 2,500 <= avg < 3,000 -> C$ 10,500
 *   - 3,000 <= avg < 4,000 -> C$ 12,000
 *   - 4,000 <= avg < 5,000 -> C$ 15,000
 *   - 5,000 <= avg < 7,000 -> C$ 18,000
 *   - avg >= 7,000         -> C$ 50,000
 * - Executed automatically each day when the system generates the daily draws.
 */
object DynamicBoothCapCalculator {

    const val MIN_DYNAMIC_CAP = 5_000.0
    const val MAX_DYNAMIC_CAP = 50_000.0
    const val LOOKBACK_DRAWS_COUNT = 3

    val VALID_TIER_CAPS: Set<Double> = setOf(
        5_000.0,
        6_500.0,
        8_500.0,
        9_000.0,
        10_500.0,
        12_000.0,
        15_000.0,
        18_000.0,
        50_000.0
    )

    /**
     * Maps the average of the last 3 sales of a draw to the corresponding automatic maximum prize cap.
     */
    fun resolveTieredDynamicPrizeCap(averageSales: Double): Double = when {
        averageSales < 1_000.0 -> 5_000.0
        averageSales < 1_500.0 -> 6_500.0
        averageSales < 2_000.0 -> 8_500.0
        averageSales < 2_500.0 -> 9_000.0
        averageSales < 3_000.0 -> 10_500.0
        averageSales < 4_000.0 -> 12_000.0
        averageSales < 5_000.0 -> 15_000.0
        averageSales < 7_000.0 -> 18_000.0
        else -> 50_000.0
    }

    /**
     * Compact human-readable Spanish description of the applied sales average bracket.
     */
    fun tierBracketLabel(averageSales: Double): String = when {
        averageSales < 1_000.0 -> "< C$ 1,000"
        averageSales < 1_500.0 -> "C$ 1,000 – 1,500"
        averageSales < 2_000.0 -> "C$ 1,500 – 2,000"
        averageSales < 2_500.0 -> "C$ 2,000 – 2,500"
        averageSales < 3_000.0 -> "C$ 2,500 – 3,000"
        averageSales < 4_000.0 -> "C$ 3,000 – 4,000"
        averageSales < 5_000.0 -> "C$ 4,000 – 5,000"
        averageSales < 7_000.0 -> "C$ 5,000 – 7,000"
        else -> "≥ C$ 7,000"
    }

    data class DynamicDrawCapEvaluation(
        val drawId: String,
        val drawName: String,
        val sampleCount: Int,
        val sumOfLastDraws: Double,
        val averageAmount: Double,
        val adjustedDynamicCap: Double
    )

    fun evaluateDrawForBooth(
        boothId: String,
        draw: DrawEntity,
        finishedRecords: List<FinishedDrawRecordEntity>
    ): DynamicDrawCapEvaluation {
        val normalizedTargetName = draw.name.trim()
        // Group by shiftDayKey so multiple seller/rotator entries on the same draw date count as 1 draw occurrence
        val recentOccurrences = finishedRecords
            .asSequence()
            .filter { rec ->
                rec.boothId == boothId &&
                    rec.drawName.trim().equals(normalizedTargetName, ignoreCase = true)
            }
            .groupBy { it.shiftDayKey }
            .map { (dayKey, dayRecords) ->
                val dayMillis = dayRecords.maxOfOrNull { it.shiftDateMillis } ?: 0L
                val dayTotal = dayRecords.sumOf { it.totalSold.coerceAtLeast(0.0) }
                Triple(dayMillis, dayKey, dayTotal)
            }
            .sortedWith(
                compareByDescending<Triple<Long, String, Double>> { it.first }
                    .thenByDescending { it.second }
            )
            .take(LOOKBACK_DRAWS_COUNT)

        val sampleCount = recentOccurrences.size
        val sum = recentOccurrences.sumOf { it.third }
        val avg = if (sampleCount > 0) sum / sampleCount.toDouble() else 0.0
        val roundedSum = round(sum * 100.0) / 100.0
        val roundedAvg = round(avg * 100.0) / 100.0
        val adjusted = resolveTieredDynamicPrizeCap(roundedAvg)

        return DynamicDrawCapEvaluation(
            drawId = draw.id,
            drawName = draw.name,
            sampleCount = sampleCount,
            sumOfLastDraws = roundedSum,
            averageAmount = roundedAvg,
            adjustedDynamicCap = adjusted
        )
    }

    /**
     * Evaluates the dynamic local cap for every permitted draw of [booth].
     */
    fun computeDynamicLimitsForBooth(
        booth: BoothEntity,
        tenantDraws: List<DrawEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>
    ): Map<String, DynamicDrawCapEvaluation> {
        val permitted = booth.permittedDrawIds.toSet()
        val targetDraws = if (permitted.isNotEmpty()) {
            tenantDraws.filter { it.id in permitted }
        } else {
            tenantDraws
        }
        return targetDraws.associate { draw ->
            draw.id to evaluateDrawForBooth(booth.id, draw, finishedRecords)
        }
    }

    /**
     * Returns an updated [BoothEntity] when any permitted draw's dynamic local cap differs
     * from the stored value (or null if the booth is not [CapMode.DYNAMIC] or already up to date).
     */
    fun applyDynamicCapsIfChanged(
        booth: BoothEntity,
        tenantDraws: List<DrawEntity>,
        finishedRecords: List<FinishedDrawRecordEntity>,
        clearTemporaryFlag: Boolean = false
    ): BoothEntity? {
        if (booth.capModeEnum != CapMode.DYNAMIC) return null
        val evaluations = computeDynamicLimitsForBooth(booth, tenantDraws, finishedRecords)
        if (evaluations.isEmpty()) return null

        val currentMap = booth.drawSalesLimitsMap
        val newMap = currentMap.toMutableMap()
        var anyCapChanged = false

        evaluations.forEach { (drawId, eval) ->
            val prev = currentMap[drawId]
            if (prev == null || abs(prev - eval.adjustedDynamicCap) > 0.009) {
                anyCapChanged = true
            }
            newMap[drawId] = eval.adjustedDynamicCap
        }

        val newCsv = BoothEntity.encodeDrawSalesLimitsCsv(newMap)
        val tempChanged = clearTemporaryFlag && booth.isLimitTemporary
        val restoredSalesLimit = if (clearTemporaryFlag && booth.isLimitTemporary) {
            booth.baselineSalesLimit.coerceAtLeast(1.0)
        } else {
            booth.salesLimit
        }
        val salesLimitChanged = abs(booth.salesLimit - restoredSalesLimit) > 0.009
        if (!anyCapChanged && booth.drawSalesLimitsCsv == newCsv && !tempChanged && !salesLimitChanged) {
            return null
        }

        return booth.copy(
            drawSalesLimitsCsv = newCsv,
            salesLimit = restoredSalesLimit,
            isLimitTemporary = if (clearTemporaryFlag) false else booth.isLimitTemporary
        )
    }

    data class DrawCapAdjustmentItem(
        val drawId: String,
        val drawName: String,
        val previousCap: Double,
        val addedAmount: Double,
        val newCap: Double,
        val payoutMultiplier: Double,
        val equivalentMaxSalePerNumber: Double
    )

    data class ManualCapAdjustmentResult(
        val updatedBooth: BoothEntity,
        val drawAdjustments: List<DrawCapAdjustmentItem>,
        val previousSalesLimit: Double,
        val newSalesLimit: Double,
        val isTemporary: Boolean
    )

    /**
     * Pure calculator for Administrator manual/temporary cap expansion on a booth.
     * - When [addedAmount] is provided (> 0), adds that amount to each target draw's current local cap.
     * - Otherwise applies [directTargetCap] directly to each target draw.
     * - Automatically increases [BoothEntity.salesLimit] when the new equivalent max sale per number
     *   exceeds the current per-ticket limit, while preserving [BoothEntity.baselineSalesLimit] for
     *   temporary adjustments so daily rollover restores it cleanly.
     */
    fun applyManualOrTemporaryCapAdjustment(
        booth: BoothEntity,
        targetDraws: List<DrawEntity>,
        addedAmount: Double? = null,
        directTargetCap: Double? = null,
        isTemporary: Boolean
    ): ManualCapAdjustmentResult {
        require(targetDraws.isNotEmpty()) { "Debe seleccionar al menos un sorteo para ajustar el tope." }
        if (addedAmount != null) {
            require(addedAmount > 0.0) { "La cantidad a agregar al tope debe ser mayor a C$ 0." }
        } else {
            require((directTargetCap ?: 0.0) > 0.0) {
                "El máximo de premio permitido por número debe ser mayor a C$ 0."
            }
        }

        val updatedLimits = booth.drawSalesLimitsMap.toMutableMap()
        booth.permittedDrawIds.forEach { id ->
            if (!updatedLimits.containsKey(id)) {
                updatedLimits[id] = booth.localSalesCapForDraw(id)
            }
        }

        val adjustments = targetDraws.map { draw ->
            val previousCap = booth.localSalesCapForDraw(draw.id)
            val rawNewCap = if (addedAmount != null) {
                previousCap + addedAmount
            } else {
                directTargetCap ?: previousCap
            }
            val cleanNewCap = round(rawNewCap.coerceAtLeast(1.0) * 100.0) / 100.0
            val effectiveAdded = round((cleanNewCap - previousCap) * 100.0) / 100.0
            updatedLimits[draw.id] = cleanNewCap

            val multiplier = draw.payoutMultiplier.coerceAtLeast(1.0)
            val equivMaxSale = round((cleanNewCap / multiplier) * 100.0) / 100.0
            DrawCapAdjustmentItem(
                drawId = draw.id,
                drawName = draw.name,
                previousCap = previousCap,
                addedAmount = effectiveAdded,
                newCap = cleanNewCap,
                payoutMultiplier = multiplier,
                equivalentMaxSalePerNumber = equivMaxSale
            )
        }

        val maxRequiredSalePerNum = adjustments.maxOfOrNull { it.equivalentMaxSalePerNumber } ?: 0.0
        val newSalesLimit = round(maxOf(booth.salesLimit, maxRequiredSalePerNum) * 100.0) / 100.0
        val preservedBaseline = if (booth.baselineSalesLimit > 0.0) booth.baselineSalesLimit else booth.salesLimit
        val newBaselineSalesLimit = if (isTemporary) {
            preservedBaseline
        } else {
            maxOf(preservedBaseline, newSalesLimit)
        }

        val updatedBooth = booth.copy(
            drawSalesLimitsCsv = BoothEntity.encodeDrawSalesLimitsCsv(updatedLimits),
            salesLimit = newSalesLimit,
            baselineSalesLimit = newBaselineSalesLimit,
            isLimitTemporary = isTemporary
        )

        return ManualCapAdjustmentResult(
            updatedBooth = updatedBooth,
            drawAdjustments = adjustments,
            previousSalesLimit = booth.salesLimit,
            newSalesLimit = newSalesLimit,
            isTemporary = isTemporary
        )
    }

    /**
     * Returns true when the automatic daily validation for dynamic booths has not yet executed
     * for the current calendar day ([serverNowMillis]).
     */
    fun isDailyValidationDue(
        lastValidatedDayKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        return lastValidatedDayKey.trim() != todayKey
    }

    /**
     * Pure batch evaluator used by the automatic daily system job across all booths/tenants.
     * Returns pairs of `(previousBooth, updatedBooth)` for every [CapMode.DYNAMIC] booth
     * whose per-draw local maximum prize caps require an automatic update.
     */
    fun evaluateDailyRolloverForAllBooths(
        booths: List<BoothEntity>,
        drawsByTenant: Map<String, List<DrawEntity>>,
        finishedRecordsByTenant: Map<String, List<FinishedDrawRecordEntity>>,
        forceOverrideTemporary: Boolean
    ): List<Pair<BoothEntity, BoothEntity>> {
        val changes = mutableListOf<Pair<BoothEntity, BoothEntity>>()
        booths.forEach { booth ->
            if (booth.capModeEnum != CapMode.DYNAMIC) return@forEach
            if (!forceOverrideTemporary && booth.isLimitTemporary) return@forEach
            val tenantDraws = drawsByTenant[booth.tenantId].orEmpty()
            val tenantRecords = finishedRecordsByTenant[booth.tenantId].orEmpty()
            val updated = applyDynamicCapsIfChanged(
                booth = booth,
                tenantDraws = tenantDraws,
                finishedRecords = tenantRecords,
                clearTemporaryFlag = forceOverrideTemporary
            ) ?: return@forEach
            changes.add(booth to updated)
        }
        return changes
    }
}
