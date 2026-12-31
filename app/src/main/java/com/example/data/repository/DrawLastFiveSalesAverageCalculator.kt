package com.example.data.repository

import com.example.data.local.FinishedDrawRecordEntity
import com.example.data.local.TicketSaleEntity
import java.util.TimeZone

/**
 * Summary of the moving average across the last N (default 5) completed/active sales dates
 * for a given draw and booth/seller.
 */
data class DrawLastFiveSalesAverage(
    val averageAmount: Double,
    val sampleCount: Int,
    val windowSize: Int = 5,
    val recentDayTotals: List<Pair<String, Double>> = emptyList()
)

object DrawLastFiveSalesAverageCalculator {

    /**
     * Computes the average total sale of the last [windowSize] (default 5) sales occurrences
     * of a draw (one occurrence per calendar day <= [targetDayKey] with sales > 0).
     *
     * Combines persisted [FinishedDrawRecordEntity] snapshots with live [TicketSaleEntity] rows
     * (taking the higher daily total when both exist for the same day) so the freshly finished
     * shift and any prior shifts are always reflected accurately without double-counting.
     */
    fun compute(
        drawId: String,
        drawName: String,
        boothId: String?,
        sellerId: String,
        targetDayKey: String,
        currentShiftTotalSold: Double,
        finishedDrawRecords: List<FinishedDrawRecordEntity>,
        tickets: List<TicketSaleEntity>,
        timeZone: TimeZone = TimeZone.getDefault(),
        windowSize: Int = 5
    ): DrawLastFiveSalesAverage {
        val safeWindow = windowSize.coerceAtLeast(1)
        val normalizedBoothId = boothId?.trim().orEmpty()
        val normalizedDrawName = drawName.trim()

        // 1. Aggregate persisted finished draw snapshots per shiftDayKey
        val recordTotalsByDay = linkedMapOf<String, Double>()
        finishedDrawRecords.forEach { rec ->
            val matchesScope = if (normalizedBoothId.isNotEmpty()) {
                rec.boothId == normalizedBoothId
            } else {
                rec.sellerId == sellerId
            }
            val matchesDraw = rec.drawId == drawId ||
                (normalizedDrawName.isNotEmpty() && rec.drawName.trim().equals(normalizedDrawName, ignoreCase = true))
            if (matchesScope && matchesDraw && rec.shiftDayKey.isNotBlank() && rec.shiftDayKey <= targetDayKey && rec.totalSold > 0.0) {
                recordTotalsByDay[rec.shiftDayKey] = (recordTotalsByDay[rec.shiftDayKey] ?: 0.0) + rec.totalSold
            }
        }

        // 2. Aggregate non-voided, non-draft ticket sales per dayKey
        val ticketTotalsByDay = linkedMapOf<String, Double>()
        tickets.forEach { ticket ->
            if (ticket.isVoided || ticket.isPosDraft || ticket.amount <= 0.0) return@forEach
            val matchesScope = if (normalizedBoothId.isNotEmpty()) {
                ticket.boothId == normalizedBoothId
            } else {
                ticket.sellerId == sellerId
            }
            if (!matchesScope || ticket.drawId != drawId) return@forEach
            val dayKey = DailyDrawRegistryBuilder.dayKeyOf(ticket.createdAt, timeZone)
            if (dayKey <= targetDayKey) {
                ticketTotalsByDay[dayKey] = (ticketTotalsByDay[dayKey] ?: 0.0) + ticket.amount
            }
        }

        // 3. Merge both sources per dayKey without double counting
        val allDayKeys = linkedSetOf<String>().apply {
            addAll(recordTotalsByDay.keys)
            addAll(ticketTotalsByDay.keys)
            if (currentShiftTotalSold > 0.0 && targetDayKey.isNotBlank()) {
                add(targetDayKey)
            }
        }

        val mergedByDay = linkedMapOf<String, Double>()
        allDayKeys.forEach { dayKey ->
            val fromRecords = recordTotalsByDay[dayKey] ?: 0.0
            val fromTickets = ticketTotalsByDay[dayKey] ?: 0.0
            var dayTotal = maxOf(fromRecords, fromTickets)
            if (dayKey == targetDayKey && currentShiftTotalSold > dayTotal) {
                dayTotal = currentShiftTotalSold
            }
            if (dayTotal > 0.0) {
                mergedByDay[dayKey] = dayTotal
            }
        }

        // 4. Take up to the last [safeWindow] most recent dates with sales > 0
        val recent = mergedByDay.entries
            .sortedByDescending { it.key }
            .take(safeWindow)
            .map { it.key to it.value }

        val avg = if (recent.isEmpty()) 0.0 else recent.sumOf { it.second } / recent.size
        return DrawLastFiveSalesAverage(
            averageAmount = avg,
            sampleCount = recent.size,
            windowSize = safeWindow,
            recentDayTotals = recent
        )
    }
}
