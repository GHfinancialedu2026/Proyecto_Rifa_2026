package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Date range presets for the Rotator's Earnings ("Ganancias") search filter.
 */
enum class RotatorDateRangePreset(val labelEs: String) {
    TODAY("Hoy"),
    LAST_7_DAYS("7 días"),
    LAST_30_DAYS("30 días"),
    ALL_TIME("Todo"),
    CUSTOM("Personalizado")
}

/**
 * Access evaluation for the Rotator Department Hub:
 * - Gestión is ALWAYS available to an authenticated Rotator.
 * - Venta (POS) is unlocked ONLY when the Rotator currently has at least one active assigned booth
 *   that is not blocked by an active titular seller.
 */
data class RotatorPortalAccessState(
    val canEnterSalesMode: Boolean,
    val liveBooths: List<BoothEntity>,
    val unblockedBooths: List<BoothEntity>,
    val blockedBySellerBooths: List<BoothEntity>,
    val activeAssignments: List<RotatorBoothAssignmentEntity>,
    val primaryActiveBooth: BoothEntity?,
    val activeDrawsSummary: String,
    val salesUnavailableReason: String
)

/**
 * Single draw earning row for the Rotator's Earnings ("Ganancias") menu.
 */
data class RotatorDrawEarningRow(
    val rowKey: String,
    val dateKey: String,
    val displayDate: String,
    val boothId: String,
    val boothName: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val ticketCount: Int,
    val playCount: Int,
    val totalSales: Double,
    val totalPrizesPaid: Double,
    val compensationType: CompensationType,
    val commissionPct: Double,
    val fixedRateApplied: Double,
    val earnedAmount: Double,
    val calculationLabel: String
)

/**
 * Aggregated earnings report for a Rotator across a chosen date interval & optional booth filter.
 */
data class RotatorEarningsReport(
    val rotatorId: String,
    val rotatorName: String,
    val compensationType: CompensationType,
    val commissionPercentage: Double,
    val fixedSalaryAmount: Double,
    val rangeLabel: String,
    val startDateKey: String?,
    val endDateKey: String?,
    val totalDrawsCount: Int,
    val totalTicketsCount: Int,
    val totalSales: Double,
    val totalPrizesPaid: Double,
    val totalEarnedAmount: Double,
    val availableBooths: List<Pair<String, String>>,
    val rows: List<RotatorDrawEarningRow>
)

enum class RotatorAssignmentTimelineStatus(val labelEs: String) {
    ACTIVE_NOW("Activo Hoy"),
    UPCOMING("Próximo"),
    COMPLETED("Finalizado"),
    REVOKED("Revocado")
}

/**
 * Enriched assignment schedule item for the Rotator's Calendar ("Calendario de Asignaciones") menu.
 */
data class RotatorCalendarAssignmentItem(
    val assignmentId: String,
    val boothId: String,
    val boothName: String,
    val boothLocation: String,
    val boothCode: String,
    val replacedSellerName: String,
    val adminName: String,
    val startDateKey: String,
    val endDateKey: String,
    val startDisplayDate: String,
    val endDisplayDate: String,
    val drawLabels: List<String>,
    val allDrawsIncluded: Boolean,
    val status: RotatorAssignmentTimelineStatus,
    val ratePerDraw: Double,
    val notes: String
) {
    val drawsSummaryLabel: String
        get() = if (allDrawsIncluded || drawLabels.isEmpty()) {
            "Todos los sorteos del puesto"
        } else {
            drawLabels.joinToString(", ")
        }
}

/**
 * Single calendar cell inside the monthly grid view.
 */
data class RotatorCalendarDayCell(
    val dayOfMonth: Int?,
    val dateKey: String?,
    val isToday: Boolean = false,
    val assignments: List<RotatorCalendarAssignmentItem> = emptyList()
) {
    val hasAssignments: Boolean get() = assignments.isNotEmpty()
    val hasActiveNow: Boolean get() = assignments.any { it.status == RotatorAssignmentTimelineStatus.ACTIVE_NOW }
    val hasUpcoming: Boolean get() = assignments.any { it.status == RotatorAssignmentTimelineStatus.UPCOMING }
}

/**
 * Full monthly calendar grid snapshot + all assignment schedule cards for the Rotator.
 */
data class RotatorCalendarMonthSnapshot(
    val year: Int,
    val monthZeroBased: Int,
    val monthTitleEs: String,
    val todayKey: String,
    val dayCells: List<RotatorCalendarDayCell>,
    val activeTodayCount: Int,
    val upcomingCount: Int,
    val allAssignments: List<RotatorCalendarAssignmentItem>,
    val monthAssignments: List<RotatorCalendarAssignmentItem>
)

/**
 * Pure deterministic domain engine powering the Rotator Department Portal:
 * - Access gating between Venta (POS) and Gestión
 * - Commission / fixed-rate earnings by sold draw with date interval search
 * - Monthly assignment calendar and shift schedule builder
 */
object RotatorPortalEngine {

    private val SPANISH_MONTHS = listOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }.format(Date(epochMillis))

    fun displayDateKey(dayKey: String): String {
        val parts = dayKey.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dayKey
    }

    fun shiftDaysKey(serverNowMillis: Long, deltaDays: Int, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        return dayKeyOf(cal.timeInMillis, timeZone)
    }

    /**
     * Evaluates whether a Rotator is currently authorized to enter Venta (POS) mode.
     */
    fun evaluateRotatorPortalAccess(
        rotator: UserEntity,
        tenantBooths: List<BoothEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        draws: List<DrawEntity>,
        activeSellerBoothSessions: Map<String, String>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorPortalAccessState {
        val drawsById = draws.associateBy { it.id }
        val boothsById = tenantBooths.associateBy { it.id }
        val rotatorAssignments = assignments.filter { it.rotatorId == rotator.id }
        val activeAssignments = rotatorAssignments.filter { a ->
            RotatorAssignmentEngine.isAssignmentLive(
                assignment = a,
                drawsById = drawsById,
                boothsById = boothsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }
        val liveBooths = RotatorAssignmentEngine.resolveLiveBoothsForRotator(
            rotatorId = rotator.id,
            tenantBooths = tenantBooths,
            assignments = rotatorAssignments,
            drawsById = drawsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val blockedBooths = liveBooths.filter { booth ->
            RotatorAssignmentEngine.isBoothBlockedByActiveSeller(booth, activeSellerBoothSessions)
        }
        val unblockedBooths = liveBooths.filter { booth ->
            !RotatorAssignmentEngine.isBoothBlockedByActiveSeller(booth, activeSellerBoothSessions)
        }

        val primaryBooth = unblockedBooths.firstOrNull()
        val activeDrawNames = if (primaryBooth != null) {
            val matchingAssigns = activeAssignments.filter { it.boothId == primaryBooth.id }
            val anyAllDraws = matchingAssigns.any { it.allDraws }
            val permittedDrawIds = matchingAssigns.flatMap { it.targetDrawIds }.distinct()
            if (anyAllDraws && permittedDrawIds.isEmpty()) {
                "Todos los sorteos asignados"
            } else if (permittedDrawIds.isEmpty()) {
                matchingAssigns.mapNotNull { it.targetDrawNames.takeIf(String::isNotBlank) }.distinct().joinToString(", ")
                    .ifBlank { "Todos los sorteos asignados" }
            } else {
                permittedDrawIds.mapNotNull { id -> drawsById[id]?.let { "${it.name} (${it.cutoffTime})" } }
                    .distinct()
                    .joinToString(", ")
                    .ifBlank { "Sorteos activos" }
            }
        } else ""

        val unavailableReason = when {
            unblockedBooths.isNotEmpty() -> ""
            blockedBooths.isNotEmpty() -> {
                val names = blockedBooths.joinToString(", ") { it.name }
                "El vendedor titular del puesto $names está activo en este momento. Puedes operar Gestión mientras tanto."
            }
            else -> "No tienes un puesto ni turno activo asignado en este horario. Consulta tu Calendario en Gestión."
        }

        return RotatorPortalAccessState(
            canEnterSalesMode = unblockedBooths.isNotEmpty(),
            liveBooths = liveBooths,
            unblockedBooths = unblockedBooths,
            blockedBySellerBooths = blockedBooths,
            activeAssignments = activeAssignments,
            primaryActiveBooth = primaryBooth,
            activeDrawsSummary = activeDrawNames,
            salesUnavailableReason = unavailableReason
        )
    }

    /**
     * Builds the Rotator's per-draw earnings ("Ganancias") report filtered by date interval and optional booth.
     */
    fun buildRotatorEarningsReport(
        rotator: UserEntity,
        tenantId: String,
        tickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        preset: RotatorDateRangePreset = RotatorDateRangePreset.LAST_30_DAYS,
        customStartDateKey: String? = null,
        customEndDateKey: String? = null,
        boothIdFilter: String? = null,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorEarningsReport {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        val (startKey, endKey, rangeLabel) = when (preset) {
            RotatorDateRangePreset.TODAY -> Triple(todayKey, todayKey, "Hoy (${displayDateKey(todayKey)})")
            RotatorDateRangePreset.LAST_7_DAYS -> {
                val s = shiftDaysKey(serverNowMillis, -6, timeZone)
                Triple(s, todayKey, "Últimos 7 días (${displayDateKey(s)} - ${displayDateKey(todayKey)})")
            }
            RotatorDateRangePreset.LAST_30_DAYS -> {
                val s = shiftDaysKey(serverNowMillis, -29, timeZone)
                Triple(s, todayKey, "Últimos 30 días (${displayDateKey(s)} - ${displayDateKey(todayKey)})")
            }
            RotatorDateRangePreset.ALL_TIME -> Triple(null, null, "Todo el historial")
            RotatorDateRangePreset.CUSTOM -> {
                val s = customStartDateKey?.takeIf { it.isNotBlank() }
                val e = customEndDateKey?.takeIf { it.isNotBlank() }
                val label = when {
                    s != null && e != null -> "${displayDateKey(s)} al ${displayDateKey(e)}"
                    s != null -> "Desde ${displayDateKey(s)}"
                    e != null -> "Hasta ${displayDateKey(e)}"
                    else -> "Intervalo personalizado"
                }
                Triple(s, e, label)
            }
        }

        val boothsById = booths.associateBy { it.id }
        val drawsById = draws.filter { it.tenantId == tenantId }.associateBy { it.id }

        val allRotatorSales = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                t.amount > 0.0 &&
                t.sellerId == rotator.id
        }

        val availableBooths = allRotatorSales
            .map { it.boothId to (boothsById[it.boothId]?.name ?: it.boothName.ifBlank { "Puesto" }) }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase(Locale.US) }

        val filteredSales = allRotatorSales.filter { t ->
            val dKey = dayKeyOf(t.createdAt, timeZone)
            val inStart = startKey == null || dKey >= startKey
            val inEnd = endKey == null || dKey <= endKey
            val inBooth = boothIdFilter.isNullOrBlank() || t.boothId == boothIdFilter
            inStart && inEnd && inBooth
        }

        val paidPrizesByDrawKey = mutableMapOf<Triple<String, String, String>, Double>()
        val paidTickets = tickets.filter { t ->
            t.tenantId == tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                t.prizePaidByUserId == rotator.id
        }
        val coveredPaidFolios = mutableSetOf<String>()
        paidTickets.groupBy { it.ticketFolioUuid }.forEach { (folio, rows) ->
            coveredPaidFolios.add(folio)
            val first = rows.first()
            val dKey = dayKeyOf(first.createdAt, timeZone)
            val draw = drawsById[first.drawId]
            val amt = rows.sumOf { line ->
                when {
                    line.prizePaidAmount > 0.0 -> line.prizePaidAmount
                    line.prizeAmount > 0.0 -> line.prizeAmount
                    else -> line.amount * (draw?.payoutMultiplier ?: 80.0)
                }
            }
            val k = Triple(first.boothId, first.drawId, dKey)
            paidPrizesByDrawKey[k] = (paidPrizesByDrawKey[k] ?: 0.0) + amt
        }
        winningNumberSales.filter { w ->
            w.tenantId == tenantId &&
                w.payoutStatusEnum == PrizePayoutStatus.PAID &&
                w.paidByUserId == rotator.id &&
                w.ticketFolioUuid !in coveredPaidFolios
        }.forEach { w ->
            val k = Triple(w.boothId, w.drawId, w.drawDateKey)
            paidPrizesByDrawKey[k] = (paidPrizesByDrawKey[k] ?: 0.0) + w.prizeAmount
        }

        // Index shift fixed-rate records for FIXED compensation rotators
        val shiftRateByDrawKey = nonWorkedShifts
            .filter { it.rotatorId == rotator.id && it.tenantId == tenantId }
            .associateBy { Triple(it.boothId, it.drawId, it.shiftDateKey) }

        val rotatorAssignments = assignments.filter { it.rotatorId == rotator.id && it.tenantId == tenantId }
        val compType = rotator.compEnum
        val pct = rotator.commissionPct.coerceAtLeast(0.0)

        val rows = filteredSales
            .groupBy { t -> Triple(t.boothId, t.drawId, dayKeyOf(t.createdAt, timeZone)) }
            .map { (key, group) ->
                val (boothId, drawId, dateKey) = key
                val booth = boothsById[boothId]
                val draw = drawsById[drawId]
                val totalSales = roundMoney(group.sumOf { it.amount })
                val prizesPaid = roundMoney(paidPrizesByDrawKey[key] ?: 0.0)
                val ticketCount = group.map { it.ticketFolioUuid }.distinct().size
                val matchingShift = shiftRateByDrawKey[key]
                val matchingAssignment = rotatorAssignments.firstOrNull { a ->
                    a.boothId == boothId &&
                        dateKey >= a.startDateKey &&
                        dateKey <= a.endDateKey &&
                        (a.allDraws || a.targetDrawIds.isEmpty() || drawId in a.targetDrawIds)
                }
                val fixedRate: Double = matchingShift?.rotatorEarnedAmount?.takeIf { it > 0.0 }
                    ?: matchingShift?.rotatorRatePerDraw?.takeIf { it > 0.0 }
                    ?: matchingAssignment?.ratePerDraw?.takeIf { it > 0.0 }
                    ?: 0.0

                val earned: Double
                val calcLabel: String
                if (compType == CompensationType.PERCENTAGE) {
                    earned = roundMoney(totalSales * (pct / 100.0))
                    calcLabel = "${"%.1f".format(Locale.US, pct)}% sobre venta"
                } else {
                    earned = roundMoney(fixedRate)
                    calcLabel = if (fixedRate > 0.0) {
                        "Tarifa fija por turno"
                    } else {
                        "Salario fijo (${rotator.fixedSalaryPeriodEnum.labelEs})"
                    }
                }

                RotatorDrawEarningRow(
                    rowKey = "${boothId}_${drawId}_${dateKey}",
                    dateKey = dateKey,
                    displayDate = displayDateKey(dateKey),
                    boothId = boothId,
                    boothName = booth?.name ?: group.firstOrNull()?.boothName?.ifBlank { "Puesto" } ?: "Puesto",
                    drawId = drawId,
                    drawName = draw?.name ?: "Sorteo",
                    drawColorHex = draw?.colorHex ?: 0xFF1565C0,
                    cutoffTime = draw?.cutoffTime.orEmpty(),
                    ticketCount = ticketCount,
                    playCount = group.size,
                    totalSales = totalSales,
                    totalPrizesPaid = prizesPaid,
                    compensationType = compType,
                    commissionPct = pct,
                    fixedRateApplied = fixedRate,
                    earnedAmount = earned,
                    calculationLabel = calcLabel
                )
            }
            .sortedWith(
                compareByDescending<RotatorDrawEarningRow> { it.dateKey }
                    .thenBy { it.cutoffTime }
                    .thenBy { it.drawName.lowercase(Locale.US) }
            )

        val effectiveFixedSalary = if (rotator.isBiweeklyFixedSalary) {
            rotator.biweeklyFixedSalary
        } else {
            rotator.monthlyFixedSalary
        }

        return RotatorEarningsReport(
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            compensationType = compType,
            commissionPercentage = pct,
            fixedSalaryAmount = effectiveFixedSalary,
            rangeLabel = rangeLabel,
            startDateKey = startKey,
            endDateKey = endKey,
            totalDrawsCount = rows.size,
            totalTicketsCount = rows.sumOf { it.ticketCount },
            totalSales = roundMoney(rows.sumOf { it.totalSales }),
            totalPrizesPaid = roundMoney(rows.sumOf { it.totalPrizesPaid }),
            totalEarnedAmount = roundMoney(rows.sumOf { it.earnedAmount }),
            availableBooths = availableBooths,
            rows = rows
        )
    }

    /**
     * Builds the Rotator's monthly Calendar grid + enriched assignment list for a given `(year, monthZeroBased)`.
     */
    fun buildRotatorCalendarMonth(
        rotatorId: String,
        year: Int,
        monthZeroBased: Int,
        assignments: List<RotatorBoothAssignmentEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        users: List<UserEntity>,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorCalendarMonthSnapshot {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        val boothsById = booths.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }
        val usersById = users.associateBy { it.id }

        val enrichedAssignments = assignments
            .filter { it.rotatorId == rotatorId }
            .map { a ->
                val booth = boothsById[a.boothId]
                val drawIds = a.targetDrawIds
                val drawLabels = drawIds.mapNotNull { id ->
                    drawsById[id]?.let { d -> "${d.name} (${d.cutoffTime})" }
                }
                val isLive = RotatorAssignmentEngine.isAssignmentLive(
                    assignment = a,
                    drawsById = drawsById,
                    boothsById = boothsById,
                    serverNowMillis = serverNowMillis,
                    timeZone = timeZone
                )
                val isActiveToday = isLive && todayKey >= a.startDateKey && todayKey <= a.endDateKey
                val status = when {
                    a.isCancelledStatus -> RotatorAssignmentTimelineStatus.REVOKED
                    isActiveToday -> RotatorAssignmentTimelineStatus.ACTIVE_NOW
                    a.isActiveStatus && a.startDateKey > todayKey -> RotatorAssignmentTimelineStatus.UPCOMING
                    else -> RotatorAssignmentTimelineStatus.COMPLETED
                }
                val replacedSeller = a.previousSellerName.takeIf { it.isNotBlank() }
                    ?: usersById[a.previousSellerId]?.fullName
                    ?: booth?.assignedSellerId?.let { usersById[it]?.fullName }
                    ?: "Vendedor titular"
                val adminName = a.adminName.takeIf { it.isNotBlank() }
                    ?: usersById[a.adminId]?.fullName
                    ?: "Administrador"

                RotatorCalendarAssignmentItem(
                    assignmentId = a.id,
                    boothId = a.boothId,
                    boothName = booth?.name ?: a.boothName.ifBlank { "Puesto" },
                    boothLocation = booth?.location.orEmpty(),
                    boothCode = booth?.displayBoothCode.orEmpty(),
                    replacedSellerName = replacedSeller,
                    adminName = adminName,
                    startDateKey = a.startDateKey,
                    endDateKey = a.endDateKey,
                    startDisplayDate = displayDateKey(a.startDateKey),
                    endDisplayDate = displayDateKey(a.endDateKey),
                    drawLabels = drawLabels,
                    allDrawsIncluded = a.allDraws || drawIds.isEmpty(),
                    status = status,
                    ratePerDraw = a.ratePerDraw,
                    notes = a.notes
                )
            }
            .sortedWith(
                compareBy<RotatorCalendarAssignmentItem> {
                    when (it.status) {
                        RotatorAssignmentTimelineStatus.ACTIVE_NOW -> 0
                        RotatorAssignmentTimelineStatus.UPCOMING -> 1
                        RotatorAssignmentTimelineStatus.COMPLETED -> 2
                        RotatorAssignmentTimelineStatus.REVOKED -> 3
                    }
                }.thenBy { it.startDateKey }.thenBy { it.boothName.lowercase(Locale.US) }
            )

        // Calendar grid (Monday = column 0 ... Sunday = column 6)
        val cal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased.coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2, ..., Sat=7
        val leadingEmpty = if (firstDayOfWeek == Calendar.SUNDAY) 6 else firstDayOfWeek - Calendar.MONDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val monthPrefix = "%04d-%02d".format(Locale.US, year, monthZeroBased.coerceIn(0, 11) + 1)
        val firstMonthDayKey = "$monthPrefix-01"
        val lastMonthDayKey = "$monthPrefix-%02d".format(Locale.US, daysInMonth)

        val activeOrHistoricalForCalendar = enrichedAssignments.filter { it.status != RotatorAssignmentTimelineStatus.REVOKED }
        val monthAssignments = enrichedAssignments.filter { a ->
            a.startDateKey <= lastMonthDayKey && a.endDateKey >= firstMonthDayKey
        }

        val cells = mutableListOf<RotatorCalendarDayCell>()
        repeat(leadingEmpty) {
            cells.add(RotatorCalendarDayCell(dayOfMonth = null, dateKey = null))
        }
        for (day in 1..daysInMonth) {
            val dKey = "$monthPrefix-%02d".format(Locale.US, day)
            val matching = activeOrHistoricalForCalendar.filter { a ->
                dKey >= a.startDateKey && dKey <= a.endDateKey
            }
            cells.add(
                RotatorCalendarDayCell(
                    dayOfMonth = day,
                    dateKey = dKey,
                    isToday = dKey == todayKey,
                    assignments = matching
                )
            )
        }
        while (cells.size % 7 != 0) {
            cells.add(RotatorCalendarDayCell(dayOfMonth = null, dateKey = null))
        }

        val monthTitle = "${SPANISH_MONTHS[monthZeroBased.coerceIn(0, 11)]} $year"

        return RotatorCalendarMonthSnapshot(
            year = year,
            monthZeroBased = monthZeroBased.coerceIn(0, 11),
            monthTitleEs = monthTitle,
            todayKey = todayKey,
            dayCells = cells,
            activeTodayCount = enrichedAssignments.count { it.status == RotatorAssignmentTimelineStatus.ACTIVE_NOW },
            upcomingCount = enrichedAssignments.count { it.status == RotatorAssignmentTimelineStatus.UPCOMING },
            allAssignments = enrichedAssignments,
            monthAssignments = monthAssignments
        )
    }
}
