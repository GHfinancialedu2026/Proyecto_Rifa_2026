package com.example.data.repository

import com.example.data.local.BoothEntity
import com.example.data.local.DailyDrawRegistryEntity
import com.example.data.local.DrawEntity
import com.example.data.local.ShiftAccountingState
import com.example.data.local.TicketSaleEntity
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Single booth row displayed in the Administrator's "Pendiente de cobro" list:
 * Nombre Puesto — Total a Recaudar (Ventas finalizadas no cobradas − Premios) — Estado (Finalizado).
 */
data class PendingBoothCollectionRow(
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val sellerDisplayName: String,
    val pendingFinishedDrawsCount: Int,
    val finishedUncollectedSales: Double,
    val finishedUncollectedPrizes: Double,
    /** Exact formula: sum of all finished uncollected draw sales minus their prizes. */
    val totalToCollect: Double,
    val statusLabel: String = "Finalizado",
    val activeDrawsSales: Double = 0.0,
    val activeDrawsCount: Int = 0,
    val hasOpenInvoice: Boolean = false,
    val overview: BoothCollectionOverview
)

/**
 * Aggregated live sales for a single currently active (not yet finished) draw across the
 * Administrator's booths.
 */
data class ActiveDrawSalesSummaryItem(
    val drawId: String,
    val drawName: String,
    val cutoffTime: String,
    val drawColorHex: Long,
    val totalSales: Double,
    val boothsSellingCount: Int,
    val ticketsCount: Int
)

/**
 * Complete snapshot powering the Administrator's Recaudaciones -> "Pendiente de cobro" screen:
 * - Total money to collect across all booths with uncollected finished draws (Sales - Prizes)
 * - Total live sales across all currently active (not yet finished) draws
 * - Ordered booth list (Nombre Puesto - Total a Recaudar - Estado: Finalizado)
 */
data class AdminPendingCollectionDashboard(
    val totalFinishedToCollect: Double,
    val totalFinishedSales: Double,
    val totalFinishedPrizes: Double,
    val totalFinishedDrawsCount: Int,
    val boothsWithPendingCount: Int,
    val totalActiveDrawsSales: Double,
    val activeDrawsWithSalesCount: Int,
    val activeDrawsBreakdown: List<ActiveDrawSalesSummaryItem>,
    val pendingBoothRows: List<PendingBoothCollectionRow>
)

/**
 * Pure deterministic domain engine for the Administrator's "Pendiente de cobro" view inside Recaudaciones.
 *
 * Guarantees a mutually exclusive partition between:
 * 1) Finished uncollected draws (`BoothCollectionOverview.pendingDraws`, where
 *    `totalToCollect = totalPendingSales - totalPendingPrizes`), and
 * 2) Active (open, not yet finished) draws (`!FinishedDrawSnapshotBuilder.isShiftFinished(...)`).
 */
object AdminPendingCollectionEngine {

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    private fun resolveMatchedBoothId(
        ticket: TicketSaleEntity,
        boothsById: Map<String, BoothEntity>,
        boothIdByNormalizedCode: Map<String, String>
    ): String? {
        if (ticket.boothId in boothsById) return ticket.boothId
        val code = ticket.boothCode.trim().uppercase()
        if (code.isNotBlank()) {
            return boothIdByNormalizedCode[code]
        }
        return null
    }

    fun buildDashboard(
        tenantId: String,
        boothOverviews: List<BoothCollectionOverview>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): AdminPendingCollectionDashboard {
        val boothsById = boothOverviews.associate { it.booth.id to it.booth }
        val boothIdByNormalizedCode = boothOverviews
            .mapNotNull { ov ->
                val code = ov.booth.boothCode.trim().uppercase()
                if (code.isNotBlank()) code to ov.booth.id else null
            }
            .toMap()

        val drawsById = draws
            .filter { it.tenantId == tenantId }
            .associateBy { it.id }

        val todayKey = FinishedDrawSnapshotBuilder.dayKeyOf(serverNowMillis, timeZone)
        val todayRegistryByDrawId = dailyRegistry
            .filter { it.tenantId == tenantId && it.drawDateKey == todayKey }
            .associateBy { it.drawId }

        val activeSalesByBooth = mutableMapOf<String, Double>()
        val activeDrawIdsByBooth = mutableMapOf<String, MutableSet<String>>()

        data class ActiveDrawAcc(
            val draw: DrawEntity,
            var totalSales: Double = 0.0,
            val boothIds: MutableSet<String> = mutableSetOf(),
            var ticketsCount: Int = 0
        )

        val activeAccByDrawId = mutableMapOf<String, ActiveDrawAcc>()

        tickets.forEach { ticket ->
            if (ticket.tenantId != tenantId ||
                ticket.isVoided ||
                ticket.isPosDraft ||
                ticket.amount <= 0.0 ||
                ticket.shiftStateEnum == ShiftAccountingState.SETTLED
            ) {
                return@forEach
            }

            val matchedBoothId = resolveMatchedBoothId(ticket, boothsById, boothIdByNormalizedCode)
                ?: return@forEach
            val draw = drawsById[ticket.drawId] ?: return@forEach

            val shiftDayKey = FinishedDrawSnapshotBuilder.dayKeyOf(ticket.createdAt, timeZone)
            val isFinishedBySnapshotRule = FinishedDrawSnapshotBuilder.isShiftFinished(
                draw = draw,
                shiftDayKey = shiftDayKey,
                todayKey = todayKey,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            val declaredTodayInRegistry = shiftDayKey == todayKey &&
                !todayRegistryByDrawId[draw.id]?.winningNumber.isNullOrBlank()

            // Strictly active draws only: not finished and not declared
            if (isFinishedBySnapshotRule || declaredTodayInRegistry) return@forEach

            activeSalesByBooth[matchedBoothId] =
                (activeSalesByBooth[matchedBoothId] ?: 0.0) + ticket.amount
            activeDrawIdsByBooth.getOrPut(matchedBoothId) { mutableSetOf() }.add(draw.id)

            val acc = activeAccByDrawId.getOrPut(draw.id) { ActiveDrawAcc(draw = draw) }
            acc.totalSales += ticket.amount
            acc.boothIds.add(matchedBoothId)
            acc.ticketsCount += 1
        }

        val activeDrawsBreakdown = activeAccByDrawId.values
            .map { acc ->
                ActiveDrawSalesSummaryItem(
                    drawId = acc.draw.id,
                    drawName = acc.draw.name,
                    cutoffTime = acc.draw.cutoffTime,
                    drawColorHex = acc.draw.colorHex,
                    totalSales = roundMoney(acc.totalSales),
                    boothsSellingCount = acc.boothIds.size,
                    ticketsCount = acc.ticketsCount
                )
            }
            .sortedWith(compareBy<ActiveDrawSalesSummaryItem> { it.cutoffTime }.thenBy { it.drawName })

        val totalActiveDrawsSales = roundMoney(activeDrawsBreakdown.sumOf { it.totalSales })

        val pendingBoothRows = boothOverviews
            .filter { it.pendingDrawsCount > 0 }
            .map { ov ->
                val sales = roundMoney(ov.totalPendingSales)
                val prizes = roundMoney(ov.totalPendingPrizes)
                val toCollect = roundMoney(sales - prizes)
                PendingBoothCollectionRow(
                    boothId = ov.booth.id,
                    boothName = ov.booth.name,
                    boothCode = ov.booth.boothCode,
                    sellerDisplayName = ov.sellerDisplayName,
                    pendingFinishedDrawsCount = ov.pendingDrawsCount,
                    finishedUncollectedSales = sales,
                    finishedUncollectedPrizes = prizes,
                    totalToCollect = toCollect,
                    statusLabel = "Finalizado",
                    activeDrawsSales = roundMoney(activeSalesByBooth[ov.booth.id] ?: 0.0),
                    activeDrawsCount = activeDrawIdsByBooth[ov.booth.id]?.size ?: 0,
                    hasOpenInvoice = ov.activeOpenInvoice != null,
                    overview = ov
                )
            }
            .sortedWith(
                compareByDescending<PendingBoothCollectionRow> { it.totalToCollect }
                    .thenBy { it.boothName.lowercase() }
            )

        val totalFinishedSales = roundMoney(pendingBoothRows.sumOf { it.finishedUncollectedSales })
        val totalFinishedPrizes = roundMoney(pendingBoothRows.sumOf { it.finishedUncollectedPrizes })
        val totalFinishedToCollect = roundMoney(pendingBoothRows.sumOf { it.totalToCollect })
        val totalFinishedDrawsCount = pendingBoothRows.sumOf { it.pendingFinishedDrawsCount }

        return AdminPendingCollectionDashboard(
            totalFinishedToCollect = totalFinishedToCollect,
            totalFinishedSales = totalFinishedSales,
            totalFinishedPrizes = totalFinishedPrizes,
            totalFinishedDrawsCount = totalFinishedDrawsCount,
            boothsWithPendingCount = pendingBoothRows.size,
            totalActiveDrawsSales = totalActiveDrawsSales,
            activeDrawsWithSalesCount = activeDrawsBreakdown.size,
            activeDrawsBreakdown = activeDrawsBreakdown,
            pendingBoothRows = pendingBoothRows
        )
    }
}
