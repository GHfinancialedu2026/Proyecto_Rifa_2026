package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.round

enum class HrMainShiftSlot(val index: Int, val labelEs: String) {
    MANANA(0, "Mañana"),
    TARDE(1, "Tarde"),
    NOCHE(2, "Noche")
}

data class HrDrawActivityRow(
    val dateKey: String,
    val drawId: String,
    val drawName: String,
    val boothId: String,
    val boothName: String,
    val workedByUser: Boolean,
    val soldByName: String,
    val ticketCount: Int,
    val salesAmount: Double,
    val earnedOrDeductedAmount: Double,
    val shiftSlot: HrMainShiftSlot = HrMainShiftSlot.MANANA,
    val soldByUserId: String = "",
    val nobodySold: Boolean = false,
    val coveringUserEarnedAmount: Double = 0.0
)

data class HrAppliedHolidayRow(
    val holidayId: String,
    val dateKey: String,
    val name: String,
    val multiplier: Double,
    val workedOnHoliday: Boolean,
    val extraPayAmount: Double
)

data class HrUserEarningsToDate(
    val user: UserEntity,
    val assignedBooths: List<BoothEntity>,
    val dailyWageEquivalent: Double,
    val monthlySalaryEquivalent: Double,
    val workedDraws: List<HrDrawActivityRow>,
    val nonWorkedDrawsWithSales: List<HrDrawActivityRow>,
    val appliedHolidays: List<HrAppliedHolidayRow>,
    val totalSalesRegistered: Double,
    val totalBaseOrCommissionGenerated: Double,
    val totalHolidayPayGenerated: Double,
    val totalNonWorkedDeductions: Double,
    val activeLoanBalance: Double,
    val activeLoanInstallment: Double,
    val totalPayGeneratedToDate: Double,
    val seniorityDays: Int,
    val calculatedAguinaldo: Double,
    val calculatedVacaciones: Double,
    val calculatedIndemnizacion: Double,
    val effectiveAguinaldo: Double,
    val effectiveVacaciones: Double,
    val hasManualBenefitOverride: Boolean,
    val totalBenefitsAccumulatedToDate: Double,
    val shift1Equivalent: Double = 0.0,
    val shift2Equivalent: Double = 0.0,
    val shift3Equivalent: Double = 0.0,
    val nonWorkedCoveredCount: Int = 0,
    val nonWorkedNobodySoldCount: Int = 0,
    val totalCoveredByOthersDeduction: Double = 0.0,
    val totalNobodySoldDeduction: Double = 0.0,
    val totalCoveringUsersEarnedAmount: Double = 0.0
)

data class HrMonthlyIncomeRow(
    val year: Int,
    val month: Int, // 1..12
    val monthLabelEs: String,
    val workedDrawsCount: Int,
    val nonWorkedDrawsCount: Int,
    val salesAmount: Double,
    val baseOrCommissionPay: Double,
    val holidayPay: Double,
    val nonWorkedDeductions: Double,
    val payrollReceiptsTotal: Double,
    val netGeneratedPay: Double,
    val monthlyAguinaldoAccrual: Double,
    val monthlyVacacionesAccrual: Double,
    val monthlyIndemnizacionAccrual: Double,
    val cumulativeBenefitsTotal: Double
)

data class HrUserAnalyticsRow(
    val user: UserEntity,
    val boothLabel: String,
    val workedDrawsCount: Int,
    val nonWorkedDrawsCount: Int,
    val activeDaysCount: Int,
    val biometricCheckInsCount: Int,
    val attendancePct: Double,
    val totalSales: Double,
    val averageSalePerDraw: Double,
    val averageSalePerDay: Double,
    val totalPrizesInPeriod: Double,
    val userGeneratedPay: Double,
    val netProfitGenerated: Double
)

data class HrPayrollRunLine(
    val user: UserEntity,
    val boothLabel: String,
    val workedDrawsCount: Int,
    val nonWorkedDrawsCount: Int,
    val grossSalaryOrCommission: Double,
    val holidayBonus: Double,
    val nonWorkedDeductions: Double,
    val loanDeduction: Double,
    val netPayable: Double,
    val aguinaldoReserve: Double,
    val vacacionesReserve: Double,
    val indemnizacionReserve: Double,
    val totalLiquidationReserve: Double
)

data class HrPayrollRunComputation(
    val category: HrPayrollCategory,
    val frequency: HrPayrollFrequency,
    val periodLabel: String,
    val startDateKey: String,
    val endDateKey: String,
    val lines: List<HrPayrollRunLine>,
    val totalGrossEarned: Double,
    val totalHolidayPay: Double,
    val totalDeductions: Double,
    val totalNetPayable: Double,
    val totalAguinaldoReserve: Double,
    val totalVacacionesReserve: Double,
    val totalIndemnizacionReserve: Double,
    val totalLiquidationCajaReserve: Double,
    val totalCajaDeducted: Double
)

data class HrLiquidationPreview(
    val user: UserEntity,
    val boothName: String,
    val hireDateMillis: Long,
    val terminationDateMillis: Long,
    val seniorityDays: Int,
    val seniorityLabel: String,
    val motive: HrLiquidationMotive,
    val pendingSalaryAmount: Double,
    val holidayPayAmount: Double,
    val aguinaldoAmount: Double,
    val vacacionesAmount: Double,
    val indemnizacionAmount: Double,
    val loanDeductionAmount: Double,
    val otherDeductionsAmount: Double,
    val grossLiquidationTotal: Double,
    val netLiquidationTotal: Double,
    val paidSalariesCount: Int = 0,
    val paidSalariesTotal: Double = 0.0,
    val averagePaidMonthlySalary: Double = 0.0,
    val averagePaidDailySalary: Double = 0.0,
    val unpaidStartDateKey: String = "",
    val unpaidEndDateKey: String = "",
    val unpaidDaysCount: Int = 0,
    val calculationBaseMonthlySalary: Double = 0.0,
    val calculationBaseDailySalary: Double = 0.0,
    val calculationBaseSourceLabel: String = "",
    val activeLoans: List<InternalLoanEntity> = emptyList(),
    val totalActiveLoanBalance: Double = 0.0,
    val applyLoanCancellationDiscount: Boolean = true,
    val aguinaldoStartDateKey: String = "",
    val vacacionesStartDateKey: String = ""
)

/**
 * Live accrued Aguinaldo & Vacaciones calculation based on average pay and elapsed time
 * starting on the first day AFTER each benefit's last settled/liquidated date (or hire date if never settled).
 */
data class HrAguinaldoVacacionesAccrual(
    val user: UserEntity,
    val asOfDateKey: String,
    val asOfMillis: Long,
    val hireDateKey: String,
    val averageMonthlyPay: Double,
    val averageDailyPay: Double,
    val payAverageSourceLabel: String,
    val lastAguinaldoSettledEndDateKey: String?,
    val lastAguinaldoSettlementFolio: String?,
    val aguinaldoStartDateKey: String,
    val aguinaldoStartMillis: Long,
    val aguinaldoElapsedDays: Int,
    val aguinaldoElapsedMonths: Double,
    val aguinaldoEquivalentDays: Double,
    val aguinaldoGeneratedAmount: Double,
    val lastVacacionesSettledEndDateKey: String?,
    val lastVacacionesSettlementFolio: String?,
    val vacacionesStartDateKey: String,
    val vacacionesStartMillis: Long,
    val vacacionesElapsedDays: Int,
    val vacacionesElapsedMonths: Double,
    val vacacionesEquivalentDays: Double,
    val vacacionesGeneratedAmount: Double,
    val combinedGeneratedAmount: Double,
    val settlementsHistory: List<HrBenefitSettlementEntity>
)

enum class HrPayrollDayStatus(val labelEs: String) {
    WORKED("TRABAJADO"),
    DOUBLE_DAY("DÍA DOBLE"),
    PARTIAL_MISSED("CON FALTANTE"),
    NON_WORKED("NO TRABAJADO")
}

data class HrPayrollUserDailyHistoryRow(
    val dateKey: String,
    val status: HrPayrollDayStatus,
    val workedDrawsCount: Int,
    val nonWorkedDrawsCount: Int,
    val salesAmount: Double,
    val earnedAmount: Double,
    val deductedAmount: Double,
    val holidayName: String? = null,
    val holidayMultiplier: Double = 1.0,
    val holidayExtraPay: Double = 0.0,
    val hasAttendanceCheckIn: Boolean = false,
    val attendanceNote: String = ""
)

data class HrPayrollUserPeriodDetail(
    val user: UserEntity,
    val startDateKey: String,
    val endDateKey: String,
    val boothLabel: String,
    val totalDaysInRange: Int,
    val workedDaysCount: Int,
    val doubleDaysCount: Int,
    val doubleDaysRows: List<HrAppliedHolidayRow>,
    val doubleDaysExtraPay: Double,
    val grossBaseOrCommission: Double,
    val loanDeduction: Double,
    val activeLoans: List<InternalLoanEntity>,
    val netPayable: Double,
    val workedDrawsCount: Int,
    val nonWorkedDrawsCount: Int,
    val nonWorkedDrawsDeductionTotal: Double,
    val nonWorkedDraws: List<HrDrawActivityRow>,
    val workedDraws: List<HrDrawActivityRow>,
    val adminNonWorkedDaysCount: Int,
    val adminNonWorkedDateKeys: List<String>,
    val staffAbsencesInPeriod: List<HrStaffAbsenceEntity> = emptyList(),
    val staffAbsenceDeductionTotal: Double = 0.0,
    val aguinaldoReserve: Double,
    val vacacionesReserve: Double,
    val indemnizacionReserve: Double,
    val totalLiquidationReserve: Double,
    val dailyHistory: List<HrPayrollUserDailyHistoryRow>
)

/**
 * Pure HR calculation engine for:
 * - User earnings & proportional benefits up to today (based on assigned-booth draws with sales)
 * - Worked vs non-worked draws with sales
 * - Annual holidays applied to Fixed-Salary staff
 * - Monthly/Annual income & cumulative benefits history
 * - User performance analytics over arbitrary date intervals
 * - Weekly / Biweekly / Monthly batch payroll runs & Caja de Liquidación reserve calculation
 * - Contract liquidation & printable cancellation invoice generation
 */
object HrManagementEngine {

    private const val AGUINALDO_RATE = 1.0 / 12.0       // 1 mes por año (8.333%)
    private const val VACACIONES_RATE = 1.0 / 12.0      // 2.5 días/mes = 30 días/año (8.333%)
    private const val INDEMNIZACION_RATE = 1.0 / 12.0   // 1 mes/año primeros 3 años (Art. 45)
    private const val MILLIS_PER_DAY = 86_400_000L

    private val MONTH_NAMES_ES = listOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )

    fun dayKeyOf(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = timeZone
        return fmt.format(Date(millis))
    }

    fun dateKeyOf(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
        dayKeyOf(millis, timeZone)

    fun displayDateOf(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        fmt.timeZone = timeZone
        return fmt.format(Date(millis))
    }

    fun parseDateKeyToStartMillis(dateKey: String, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        val parts = dateKey.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (y < 2000 || y > 2100 || m !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun parseDateKeyToEndMillis(dateKey: String, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        val start = parseDateKeyToStartMillis(dateKey, timeZone) ?: return null
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = start
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    /**
     * Returns the yyyy-MM-dd date key immediately following [dateKey] (+1 calendar day).
     */
    fun nextDayKey(dateKey: String, timeZone: TimeZone = TimeZone.getDefault()): String {
        val start = parseDateKeyToStartMillis(dateKey, timeZone) ?: return dateKey
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = start
            add(Calendar.DAY_OF_MONTH, 1)
        }
        return dayKeyOf(cal.timeInMillis, timeZone)
    }

    /**
     * Inclusive calendar day count from [startDateKey] to [endDateKey]; returns 0 if endDateKey < startDateKey.
     */
    fun daysBetweenInclusive(
        startDateKey: String,
        endDateKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val startMs = parseDateKeyToStartMillis(startDateKey, timeZone) ?: return 0
        val endMs = parseDateKeyToStartMillis(endDateKey, timeZone) ?: return 0
        if (endMs < startMs) return 0
        return (((endMs - startMs) + (MILLIS_PER_DAY / 2L)) / MILLIS_PER_DAY).toInt() + 1
    }

    fun formatDisplayDateKey(dateKey: String, timeZone: TimeZone = TimeZone.getDefault()): String {
        val ms = parseDateKeyToStartMillis(dateKey, timeZone) ?: return dateKey
        return displayDateOf(ms, timeZone)
    }

    fun yearOf(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR)
    }

    fun monthOf(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return cal.get(Calendar.MONTH) + 1
    }

    fun resolveAssignedBooths(user: UserEntity, allBooths: List<BoothEntity>): List<BoothEntity> {
        val tenantBooths = allBooths.filter { it.tenantId == user.tenantId }
        return when (user.roleEnum) {
            UserRole.ADMINISTRATOR -> tenantBooths.filter { it.adminId == user.id }
            UserRole.SELLER -> tenantBooths.filter {
                it.assignedSellerId == user.id ||
                    (user.assignedBoothId.isNotBlank() && it.id == user.assignedBoothId)
            }
            else -> emptyList()
        }
    }

    fun resolveDailyWageEquivalent(user: UserEntity): Double {
        if (user.compEnum != CompensationType.FIXED) return 0.0
        val shiftSum = user.shift1Wage + user.shift2Wage + user.shift3Wage
        return when {
            user.dailyWage > 0.0 -> user.dailyWage
            shiftSum > 0.0 -> shiftSum
            user.isBiweeklyFixedSalary && user.biweeklyFixedSalary > 0.0 -> user.biweeklyFixedSalary / 15.0
            user.monthlyFixedSalary > 0.0 -> user.monthlyFixedSalary / 30.0
            else -> 0.0
        }
    }

    fun resolveMonthlySalaryEquivalent(user: UserEntity): Double {
        if (user.compEnum != CompensationType.FIXED) return 0.0
        return when {
            user.dailyWage > 0.0 -> user.dailyWage * 30.0
            user.monthlyFixedSalary > 0.0 -> user.monthlyFixedSalary
            user.isBiweeklyFixedSalary && user.biweeklyFixedSalary > 0.0 -> user.biweeklyFixedSalary * 2.0
            else -> resolveDailyWageEquivalent(user) * 30.0
        }
    }

    /**
     * Classifies a [DrawEntity] into one of the 3 main daily draw slots: Mañana, Tarde, or Noche.
     */
    fun resolveMainShiftSlot(draw: DrawEntity?, orderedDraws: List<DrawEntity>): HrMainShiftSlot {
        val lowerName = draw?.name?.lowercase(Locale.ROOT).orEmpty()
        when {
            lowerName.contains("mañ") || lowerName.contains("manan") || lowerName.contains("am") -> return HrMainShiftSlot.MANANA
            lowerName.contains("tard") || lowerName.contains("vesp") -> return HrMainShiftSlot.TARDE
            lowerName.contains("noch") || lowerName.contains("noct") -> return HrMainShiftSlot.NOCHE
        }
        val hour = draw?.cutoffTime?.split(":")?.firstOrNull()?.trim()?.toIntOrNull()
        if (hour != null) {
            return when {
                hour < 13 -> HrMainShiftSlot.MANANA
                hour < 18 -> HrMainShiftSlot.TARDE
                else -> HrMainShiftSlot.NOCHE
            }
        }
        val idx = if (draw != null) orderedDraws.indexOfFirst { it.id == draw.id } else -1
        return when ((if (idx >= 0) idx else 0) % 3) {
            0 -> HrMainShiftSlot.MANANA
            1 -> HrMainShiftSlot.TARDE
            else -> HrMainShiftSlot.NOCHE
        }
    }

    /**
     * Resolves the exact per-draw wage equivalent for [shiftSlot] (Mañana / Tarde / Noche) based on
     * 3 main daily draws. Respects custom per-shift wages when they match [UserEntity.dailyWage],
     * otherwise divides `resolveDailyWageEquivalent(user) / 3.0`.
     */
    fun resolvePerDrawWage(user: UserEntity, shiftSlot: HrMainShiftSlot): Double {
        if (user.compEnum != CompensationType.FIXED) return 0.0
        val dailyEq = resolveDailyWageEquivalent(user)
        val shiftSum = user.shift1Wage + user.shift2Wage + user.shift3Wage
        val specificSlotWage = when (shiftSlot) {
            HrMainShiftSlot.MANANA -> user.shift1Wage
            HrMainShiftSlot.TARDE -> user.shift2Wage
            HrMainShiftSlot.NOCHE -> user.shift3Wage
        }
        if (specificSlotWage > 0.0 && (user.dailyWage <= 0.0 || kotlin.math.abs(shiftSum - user.dailyWage) <= 1.5)) {
            return roundMoney(specificSlotWage)
        }
        return if (dailyEq > 0.0) roundMoney(dailyEq / 3.0) else 0.0
    }

    /**
     * Returns true if [draw]'s cutoff time has already passed relative to [asOfMillis] on [dateKey]
     * (always true for dates strictly before today).
     */
    private fun hasDrawElapsedBy(
        dateKey: String,
        draw: DrawEntity,
        asOfMillis: Long,
        timeZone: TimeZone
    ): Boolean {
        val todayKey = dayKeyOf(asOfMillis, timeZone)
        if (dateKey < todayKey) return true
        if (dateKey > todayKey) return false
        val parts = draw.cutoffTime.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return true
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = asOfMillis }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val cutoffMinutes = h * 60 + m
        return nowMinutes >= cutoffMinutes
    }

    /**
     * Computes what a covering user (e.g., Rotator or another Seller) earned for selling [salesAmount]
     * in [shiftSlot].
     */
    private fun resolveCoveringUserEarning(
        coveringUser: UserEntity?,
        shiftSlot: HrMainShiftSlot,
        salesAmount: Double,
        fallbackDeduction: Double,
        assignmentRateOverride: Double = 0.0
    ): Double {
        if (coveringUser == null) return roundMoney(fallbackDeduction)
        return if (coveringUser.compEnum == CompensationType.FIXED) {
            val ownRate = resolvePerDrawWage(coveringUser, shiftSlot)
            when {
                ownRate > 0.0 -> ownRate
                assignmentRateOverride > 0.0 -> roundMoney(assignmentRateOverride)
                else -> roundMoney(fallbackDeduction)
            }
        } else {
            val pct = coveringUser.commissionPct.coerceAtLeast(0.0)
            roundMoney(salesAmount * (pct / 100.0))
        }
    }

    /**
     * Computes exact seniority severance according to Nicaragua Labor Code Art. 45:
     * - Years 1..3: 1 month salary per year
     * - Years 4..6: 20 days salary per year
     * - Cap: 5 months of salary
     */
    fun computeArt45Indemnizacion(monthlyBase: Double, seniorityDays: Int): Double {
        if (monthlyBase <= 0.0 || seniorityDays <= 0) return 0.0
        val years = seniorityDays.toDouble() / 365.0
        val first3Years = years.coerceAtMost(3.0)
        val years4To6 = (years - 3.0).coerceIn(0.0, 3.0)
        val monthsEarned = (first3Years * 1.0) + (years4To6 * (20.0 / 30.0))
        return roundMoney(monthlyBase * monthsEarned.coerceAtMost(5.0))
    }

    fun formatSeniorityLabel(seniorityDays: Int): String {
        val safeDays = seniorityDays.coerceAtLeast(0)
        val years = safeDays / 365
        val remAfterYears = safeDays % 365
        val months = remAfterYears / 30
        val days = remAfterYears % 30
        return buildList {
            if (years > 0) add("$years año(s)")
            if (months > 0) add("$months mes(es)")
            add("$days día(s)")
        }.joinToString(", ")
    }

    /**
     * Computes live earnings, worked draws (3 main daily draws: Mañana, Tarde, Noche),
     * non-worked draws (both covered by someone else AND turns where nobody sold),
     * applied holidays (for fixed-pay users), and proportional benefits up to [asOfMillis].
     */
    fun computeUserEarningsAndShiftsToDate(
        user: UserEntity,
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        asOfMillis: Long,
        rangeStartMillis: Long? = null,
        timeZone: TimeZone = TimeZone.getDefault(),
        rotatorAssignments: List<RotatorBoothAssignmentEntity> = emptyList()
    ): HrUserEarningsToDate {
        val effectiveStart = rangeStartMillis ?: user.effectiveStartDateMillis
        val effectiveEnd = max(effectiveStart, asOfMillis)
        val drawsById = allDraws.associateBy { it.id }
        val boothsById = allBooths.associateBy { it.id }
        val usersById = allUsers.associateBy { it.id }

        val assignedBooths = resolveAssignedBooths(user, allBooths)
        val assignedBoothIds = assignedBooths.map { it.id }.toSet()

        val validTickets = allTickets.filter { t ->
            t.tenantId == user.tenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                !t.isLoyaltyFreeTicket &&
                t.createdAt in effectiveStart..effectiveEnd
        }

        val workedDraws = mutableListOf<HrDrawActivityRow>()
        val nonWorkedDraws = mutableListOf<HrDrawActivityRow>()
        val accountedSlots = mutableSetOf<String>() // "dateKey|drawId|boothId"

        val dailyWageEq = resolveDailyWageEquivalent(user)
        val monthlySalaryEq = resolveMonthlySalaryEquivalent(user)
        val shift1Eq = resolvePerDrawWage(user, HrMainShiftSlot.MANANA)
        val shift2Eq = resolvePerDrawWage(user, HrMainShiftSlot.TARDE)
        val shift3Eq = resolvePerDrawWage(user, HrMainShiftSlot.NOCHE)

        // All calendar dates where the tenant recorded any ticket sales within the range
        val tenantOperatingDateKeys = validTickets.map { dayKeyOf(it.createdAt, timeZone) }.toMutableSet()

        when (user.roleEnum) {
            UserRole.SELLER -> {
                // Group all tickets on the seller's assigned booths (or directly sold by the seller) by (dateKey, drawId, boothId)
                val relevantTickets = validTickets.filter { t ->
                    t.sellerId == user.id || (assignedBoothIds.isNotEmpty() && t.boothId in assignedBoothIds)
                }
                val grouped = relevantTickets.groupBy { t ->
                    Triple(dayKeyOf(t.createdAt, timeZone), t.drawId, t.boothId)
                }
                grouped.forEach { (key, groupTickets) ->
                    val (dKey, drawId, boothId) = key
                    val slotKey = "$dKey|$drawId|$boothId"
                    accountedSlots.add(slotKey)
                    val booth = boothsById[boothId]
                    val orderedDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, allDraws)
                    val drawObj = drawsById[drawId]
                    val shiftSlot = resolveMainShiftSlot(drawObj, orderedDraws)
                    val drawName = drawObj?.name ?: "Sorteo ${shiftSlot.labelEs}"
                    val boothName = booth?.name ?: groupTickets.firstOrNull()?.boothName.orEmpty().ifBlank { "Puesto" }

                    val userTickets = groupTickets.filter { it.sellerId == user.id }
                    val otherTickets = groupTickets.filter { it.sellerId != user.id }

                    if (userTickets.isNotEmpty()) {
                        val sales = userTickets.sumOf { it.amount }
                        val earned = if (user.compEnum == CompensationType.FIXED) {
                            resolvePerDrawWage(user, shiftSlot)
                        } else {
                            roundMoney(sales * (user.commissionPct.coerceAtLeast(0.0) / 100.0))
                        }
                        workedDraws.add(
                            HrDrawActivityRow(
                                dateKey = dKey,
                                drawId = drawId,
                                drawName = drawName,
                                boothId = boothId,
                                boothName = boothName,
                                workedByUser = true,
                                soldByName = user.fullName,
                                ticketCount = userTickets.size,
                                salesAmount = roundMoney(sales),
                                earnedOrDeductedAmount = earned,
                                shiftSlot = shiftSlot,
                                soldByUserId = user.id,
                                nobodySold = false,
                                coveringUserEarnedAmount = 0.0
                            )
                        )
                    } else if (otherTickets.isNotEmpty() && boothId in assignedBoothIds) {
                        // Draw on this seller's assigned booth REGISTERED SALES by someone else (e.g., Rotator) -> Non-worked draw!
                        val sales = otherTickets.sumOf { it.amount }
                        val coverSellerId = otherTickets.groupBy { it.sellerId }
                            .maxByOrNull { (_, list) -> list.sumOf { it.amount } }?.key
                            ?: otherTickets.first().sellerId
                        val coverUser = usersById[coverSellerId]
                        val coverName = if (coverUser != null) {
                            "${coverUser.fullName} (${coverUser.roleEnum.labelEs})"
                        } else {
                            "Rotador / Suplente"
                        }
                        val deduction = if (user.compEnum == CompensationType.FIXED) {
                            resolvePerDrawWage(user, shiftSlot)
                        } else {
                            roundMoney(sales * (user.commissionPct.coerceAtLeast(0.0) / 100.0))
                        }
                        val coverEarned = resolveCoveringUserEarning(
                            coveringUser = coverUser,
                            shiftSlot = shiftSlot,
                            salesAmount = sales,
                            fallbackDeduction = deduction
                        )
                        nonWorkedDraws.add(
                            HrDrawActivityRow(
                                dateKey = dKey,
                                drawId = drawId,
                                drawName = drawName,
                                boothId = boothId,
                                boothName = boothName,
                                workedByUser = false,
                                soldByName = coverName,
                                ticketCount = otherTickets.size,
                                salesAmount = roundMoney(sales),
                                earnedOrDeductedAmount = deduction,
                                shiftSlot = shiftSlot,
                                soldByUserId = coverSellerId,
                                nobodySold = false,
                                coveringUserEarnedAmount = coverEarned
                            )
                        )
                    }
                }

                // Union any persisted SellerNonWorkedShiftEntity with sales not yet matched by tickets
                nonWorkedShifts
                    .filter { sh ->
                        sh.tenantId == user.tenantId &&
                            sh.sellerId == user.id &&
                            !sh.isCancelled &&
                            sh.shiftDateMillis in effectiveStart..effectiveEnd
                    }
                    .forEach { sh ->
                        tenantOperatingDateKeys.add(sh.shiftDateKey)
                        val slotKey = "${sh.shiftDateKey}|${sh.drawId}|${sh.boothId}"
                        if (slotKey !in accountedSlots) {
                            accountedSlots.add(slotKey)
                            val booth = boothsById[sh.boothId]
                            val orderedDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, allDraws)
                            val drawObj = drawsById[sh.drawId]
                            val shiftSlot = resolveMainShiftSlot(drawObj, orderedDraws)
                            val nobodySold = !sh.rotatorSoldInDraw && sh.rotatorSalesTotal <= 0.0
                            val deduction = when {
                                user.compEnum == CompensationType.FIXED -> {
                                    val baseRate = resolvePerDrawWage(user, shiftSlot)
                                    if (baseRate > 0.0) baseRate else sh.sellerShiftWageDeduction
                                }
                                else -> roundMoney(sh.rotatorSalesTotal * (user.commissionPct.coerceAtLeast(0.0) / 100.0))
                            }
                            val coverUser = usersById[sh.rotatorId]
                            val coverEarned = if (nobodySold) {
                                0.0
                            } else {
                                resolveCoveringUserEarning(
                                    coveringUser = coverUser,
                                    shiftSlot = shiftSlot,
                                    salesAmount = sh.rotatorSalesTotal,
                                    fallbackDeduction = deduction,
                                    assignmentRateOverride = sh.rotatorEarnedAmount
                                )
                            }
                            nonWorkedDraws.add(
                                HrDrawActivityRow(
                                    dateKey = sh.shiftDateKey,
                                    drawId = sh.drawId,
                                    drawName = sh.drawName.ifBlank { drawObj?.name ?: "Sorteo ${shiftSlot.labelEs}" },
                                    boothId = sh.boothId,
                                    boothName = sh.boothName,
                                    workedByUser = false,
                                    soldByName = if (nobodySold) {
                                        "Nadie vendió en este turno y fecha"
                                    } else {
                                        coverUser?.let { "${it.fullName} (${it.roleEnum.labelEs})" }
                                            ?: sh.rotatorName.ifBlank { "Rotador / Suplente" }
                                    },
                                    ticketCount = if (nobodySold) 0 else sh.rotatorTicketCount,
                                    salesAmount = if (nobodySold) 0.0 else roundMoney(sh.rotatorSalesTotal),
                                    earnedOrDeductedAmount = deduction,
                                    shiftSlot = shiftSlot,
                                    soldByUserId = if (nobodySold) "" else sh.rotatorId,
                                    nobodySold = nobodySold,
                                    coveringUserEarnedAmount = coverEarned
                                )
                            )
                        }
                    }

                // Detect shifts where NOBODY sold on the seller's assigned booth(s) across the 3 main daily draws
                // on every operating date in the evaluated range.
                val startKey = dayKeyOf(effectiveStart, timeZone)
                val endKey = dayKeyOf(effectiveEnd, timeZone)
                val evalDates = tenantOperatingDateKeys.filter { it in startKey..endKey }.sorted()
                assignedBooths.forEach { booth ->
                    val mainDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, allDraws).take(3)
                    evalDates.forEach { dKey ->
                        mainDraws.forEach { drawObj ->
                            val slotKey = "$dKey|${drawObj.id}|${booth.id}"
                            if (slotKey !in accountedSlots && hasDrawElapsedBy(dKey, drawObj, effectiveEnd, timeZone)) {
                                accountedSlots.add(slotKey)
                                val shiftSlot = resolveMainShiftSlot(drawObj, mainDraws)
                                val deduction = if (user.compEnum == CompensationType.FIXED) {
                                    resolvePerDrawWage(user, shiftSlot)
                                } else {
                                    0.0
                                }
                                nonWorkedDraws.add(
                                    HrDrawActivityRow(
                                        dateKey = dKey,
                                        drawId = drawObj.id,
                                        drawName = drawObj.name,
                                        boothId = booth.id,
                                        boothName = booth.name,
                                        workedByUser = false,
                                        soldByName = "Nadie vendió en este turno y fecha",
                                        ticketCount = 0,
                                        salesAmount = 0.0,
                                        earnedOrDeductedAmount = deduction,
                                        shiftSlot = shiftSlot,
                                        soldByUserId = "",
                                        nobodySold = true,
                                        coveringUserEarnedAmount = 0.0
                                    )
                                )
                            }
                        }
                    }
                }
            }

            UserRole.ROTATOR -> {
                val myTickets = validTickets.filter { it.sellerId == user.id }
                val grouped = myTickets.groupBy { t ->
                    Triple(dayKeyOf(t.createdAt, timeZone), t.drawId, t.boothId)
                }
                grouped.forEach { (key, groupTickets) ->
                    val (dKey, drawId, boothId) = key
                    val slotKey = "$dKey|$drawId|$boothId"
                    accountedSlots.add(slotKey)
                    val booth = boothsById[boothId]
                    val orderedDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, allDraws)
                    val drawObj = drawsById[drawId]
                    val shiftSlot = resolveMainShiftSlot(drawObj, orderedDraws)
                    val sales = groupTickets.sumOf { it.amount }
                    val matchingAssignment = rotatorAssignments.firstOrNull { a ->
                        a.tenantId == user.tenantId &&
                            a.rotatorId == user.id &&
                            a.boothId == boothId &&
                            a.status != RotatorBoothAssignmentEntity.STATUS_CANCELLED &&
                            dKey >= a.startDateKey &&
                            dKey <= a.endDateKey &&
                            (a.allDraws || drawId in a.targetDrawIds)
                    }
                    val earned = if (user.compEnum == CompensationType.FIXED) {
                        val ownRate = resolvePerDrawWage(user, shiftSlot)
                        when {
                            ownRate > 0.0 -> ownRate
                            matchingAssignment != null && matchingAssignment.ratePerDraw > 0.0 -> roundMoney(matchingAssignment.ratePerDraw)
                            else -> SellerFinanzasEngine.resolveFixedShiftRate(user, drawId, orderedDraws)
                        }
                    } else {
                        roundMoney(sales * (user.commissionPct.coerceAtLeast(0.0) / 100.0))
                    }
                    workedDraws.add(
                        HrDrawActivityRow(
                            dateKey = dKey,
                            drawId = drawId,
                            drawName = drawObj?.name ?: "Sorteo ${shiftSlot.labelEs}",
                            boothId = boothId,
                            boothName = booth?.name ?: groupTickets.firstOrNull()?.boothName.orEmpty().ifBlank { "Puesto" },
                            workedByUser = true,
                            soldByName = user.fullName,
                            ticketCount = groupTickets.size,
                            salesAmount = roundMoney(sales),
                            earnedOrDeductedAmount = earned,
                            shiftSlot = shiftSlot,
                            soldByUserId = user.id,
                            nobodySold = false,
                            coveringUserEarnedAmount = 0.0
                        )
                    )
                }

                // Check assigned rotator draws where the rotator did NOT make sales
                val startKey = dayKeyOf(effectiveStart, timeZone)
                val endKey = dayKeyOf(effectiveEnd, timeZone)
                val myAssignments = rotatorAssignments.filter { a ->
                    a.tenantId == user.tenantId &&
                        a.rotatorId == user.id &&
                        a.status != RotatorBoothAssignmentEntity.STATUS_CANCELLED &&
                        a.endDateKey >= startKey &&
                        a.startDateKey <= endKey
                }
                myAssignments.forEach { assignment ->
                    val booth = boothsById[assignment.boothId]
                    val orderedDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, allDraws)
                    val targetDraws = if (assignment.allDraws) {
                        orderedDraws.take(3)
                    } else {
                        val ids = assignment.targetDrawIds.toSet()
                        orderedDraws.filter { it.id in ids }
                    }
                    val rangeFrom = maxOf(startKey, assignment.startDateKey)
                    val rangeTo = minOf(endKey, assignment.endDateKey)
                    val rangeDates = enumerateDateKeysBetween(rangeFrom, rangeTo, timeZone, maxDays = 90)
                    rangeDates.forEach { dKey ->
                        targetDraws.forEach { drawObj ->
                            val slotKey = "$dKey|${drawObj.id}|${assignment.boothId}"
                            if (slotKey !in accountedSlots && hasDrawElapsedBy(dKey, drawObj, effectiveEnd, timeZone)) {
                                accountedSlots.add(slotKey)
                                val shiftSlot = resolveMainShiftSlot(drawObj, orderedDraws)
                                val otherTickets = validTickets.filter { t ->
                                    t.boothId == assignment.boothId &&
                                        t.drawId == drawObj.id &&
                                        dayKeyOf(t.createdAt, timeZone) == dKey &&
                                        t.sellerId != user.id
                                }
                                val rotRate = if (user.compEnum == CompensationType.FIXED) {
                                    resolvePerDrawWage(user, shiftSlot).takeIf { it > 0.0 }
                                        ?: assignment.ratePerDraw.coerceAtLeast(0.0)
                                } else {
                                    roundMoney(otherTickets.sumOf { it.amount } * (user.commissionPct.coerceAtLeast(0.0) / 100.0))
                                }
                                if (otherTickets.isNotEmpty()) {
                                    val sales = otherTickets.sumOf { it.amount }
                                    val coverId = otherTickets.groupBy { it.sellerId }
                                        .maxByOrNull { (_, list) -> list.sumOf { it.amount } }?.key
                                        ?: otherTickets.first().sellerId
                                    val coverUser = usersById[coverId]
                                    val coverName = coverUser?.let { "${it.fullName} (${it.roleEnum.labelEs})" } ?: "Otro Vendedor"
                                    val coverEarned = resolveCoveringUserEarning(
                                        coveringUser = coverUser,
                                        shiftSlot = shiftSlot,
                                        salesAmount = sales,
                                        fallbackDeduction = rotRate
                                    )
                                    nonWorkedDraws.add(
                                        HrDrawActivityRow(
                                            dateKey = dKey,
                                            drawId = drawObj.id,
                                            drawName = drawObj.name,
                                            boothId = assignment.boothId,
                                            boothName = assignment.boothName.ifBlank { booth?.name ?: "Puesto" },
                                            workedByUser = false,
                                            soldByName = coverName,
                                            ticketCount = otherTickets.size,
                                            salesAmount = roundMoney(sales),
                                            earnedOrDeductedAmount = roundMoney(rotRate),
                                            shiftSlot = shiftSlot,
                                            soldByUserId = coverId,
                                            nobodySold = false,
                                            coveringUserEarnedAmount = coverEarned
                                        )
                                    )
                                } else {
                                    nonWorkedDraws.add(
                                        HrDrawActivityRow(
                                            dateKey = dKey,
                                            drawId = drawObj.id,
                                            drawName = drawObj.name,
                                            boothId = assignment.boothId,
                                            boothName = assignment.boothName.ifBlank { booth?.name ?: "Puesto" },
                                            workedByUser = false,
                                            soldByName = "Nadie vendió en este turno y fecha",
                                            ticketCount = 0,
                                            salesAmount = 0.0,
                                            earnedOrDeductedAmount = roundMoney(rotRate),
                                            shiftSlot = shiftSlot,
                                            soldByUserId = "",
                                            nobodySold = true,
                                            coveringUserEarnedAmount = 0.0
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            UserRole.ADMINISTRATOR -> {
                val adminTickets = validTickets.filter { it.boothId in assignedBoothIds }
                val grouped = adminTickets.groupBy { t ->
                    Triple(dayKeyOf(t.createdAt, timeZone), t.drawId, t.boothId)
                }
                grouped.forEach { (key, groupTickets) ->
                    val (dKey, drawId, boothId) = key
                    val booth = boothsById[boothId]
                    val orderedDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, allDraws)
                    val drawObj = drawsById[drawId]
                    val shiftSlot = resolveMainShiftSlot(drawObj, orderedDraws)
                    val sales = groupTickets.sumOf { it.amount }
                    val earned = if (user.compEnum == CompensationType.PERCENTAGE) {
                        roundMoney(sales * (user.commissionPct.coerceAtLeast(0.0) / 100.0))
                    } else {
                        0.0
                    }
                    workedDraws.add(
                        HrDrawActivityRow(
                            dateKey = dKey,
                            drawId = drawId,
                            drawName = drawObj?.name ?: "Sorteo",
                            boothId = boothId,
                            boothName = booth?.name ?: "Puesto",
                            workedByUser = true,
                            soldByName = user.fullName,
                            ticketCount = groupTickets.size,
                            salesAmount = roundMoney(sales),
                            earnedOrDeductedAmount = earned,
                            shiftSlot = shiftSlot,
                            soldByUserId = user.id
                        )
                    )
                }
            }

            else -> {
                // Staff roles (HR, CASHIER, MANAGEMENT, OWNER): salary accrues by elapsed calendar days
            }
        }

        // Compute base or commission generated in range
        val daysInRange = (((effectiveEnd - effectiveStart) / MILLIS_PER_DAY).toInt() + 1).coerceAtLeast(1)
        val totalBaseOrCommission = when {
            user.roleEnum == UserRole.SELLER -> {
                workedDraws.sumOf { it.earnedOrDeductedAmount }
            }
            user.roleEnum == UserRole.ROTATOR -> {
                val manualCredits = substituteShifts
                    .filter { it.tenantId == user.tenantId && it.rotatorId == user.id && it.createdAt in effectiveStart..effectiveEnd }
                    .sumOf { it.shiftWageAmount }
                workedDraws.sumOf { it.earnedOrDeductedAmount } + manualCredits
            }
            user.compEnum == CompensationType.FIXED -> {
                dailyWageEq * daysInRange
            }
            else -> {
                workedDraws.sumOf { it.earnedOrDeductedAmount }
            }
        }

        // Apply configured holidays to Fixed-Salary users
        val workedDateKeys = workedDraws.map { it.dateKey }.toSet()
        val startDayKey = dayKeyOf(effectiveStart, timeZone)
        val endDayKey = dayKeyOf(effectiveEnd, timeZone)
        val appliedHolidays = if (user.compEnum == CompensationType.FIXED && dailyWageEq > 0.0) {
            holidays
                .filter { h ->
                    h.tenantId == user.tenantId &&
                        h.appliesToFixedSalary &&
                        h.dateKey >= startDayKey &&
                        h.dateKey <= endDayKey
                }
                .sortedBy { it.dateKey }
                .map { h ->
                    val workedOnHoliday = if (user.roleEnum.isStandardSeller) {
                        h.dateKey in workedDateKeys
                    } else {
                        true // salaried office/admin staff active on holiday
                    }
                    val extraFactor = (h.payMultiplier - 1.0).coerceAtLeast(0.0)
                    val extraPay = if (workedOnHoliday) {
                        roundMoney(dailyWageEq * extraFactor)
                    } else {
                        // Paid rest holiday for fixed-salary seller who didn't work that day
                        roundMoney(dailyWageEq)
                    }
                    HrAppliedHolidayRow(
                        holidayId = h.id,
                        dateKey = h.dateKey,
                        name = h.name,
                        multiplier = h.payMultiplier,
                        workedOnHoliday = workedOnHoliday,
                        extraPayAmount = extraPay
                    )
                }
        } else {
            emptyList()
        }
        val totalHolidayPay = appliedHolidays.sumOf { it.extraPayAmount }

        val coveredRows = nonWorkedDraws.filter { !it.nobodySold }
        val nobodyRows = nonWorkedDraws.filter { it.nobodySold }
        val totalCoveredDeduction = coveredRows.sumOf { it.earnedOrDeductedAmount }
        val totalNobodyDeduction = nobodyRows.sumOf { it.earnedOrDeductedAmount }
        val totalNonWorkedDeductions = totalCoveredDeduction + totalNobodyDeduction
        val totalCoveringEarned = coveredRows.sumOf { it.coveringUserEarnedAmount }

        val activeLoans = internalLoans.filter { loan ->
            loan.tenantId == user.tenantId &&
                loan.employeeId == user.id &&
                loan.statusEnum == ApprovalStatus.APPROVED &&
                loan.remainingBalance > 0.01
        }
        val activeLoanBalance = activeLoans.sumOf { it.remainingBalance }
        val activeLoanInstallment = activeLoans.sumOf { it.periodicDeductionAmount }

        val totalPayGenerated = (totalBaseOrCommission + totalHolidayPay).coerceAtLeast(0.0)

        // Seniority and proportional benefits up to asOfMillis
        val seniorityDays = (((effectiveEnd - user.effectiveStartDateMillis).coerceAtLeast(0L)) / MILLIS_PER_DAY).toInt()
        val currentYear = yearOf(effectiveEnd, timeZone)
        val overrideForYear = benefitOverrides.firstOrNull {
            it.tenantId == user.tenantId && it.userId == user.id && it.year == currentYear
        }

        val benefitBaseMonthly = if (user.compEnum == CompensationType.FIXED && monthlySalaryEq > 0.0) {
            monthlySalaryEq
        } else {
            val monthsActive = (seniorityDays.toDouble() / 30.0).coerceAtLeast(1.0)
            totalPayGenerated / monthsActive
        }

        // Proportional Aguinaldo (1/12 of earned pay) & Vacaciones (1/12 minus days taken)
        val calcAguinaldo = roundMoney(totalPayGenerated * AGUINALDO_RATE)
        val vacationDaysTakenDeduction = if (overrideForYear != null && overrideForYear.vacacionesDaysTaken > 0.0) {
            overrideForYear.vacacionesDaysTaken * (benefitBaseMonthly / 30.0)
        } else 0.0
        val calcVacaciones = roundMoney((totalPayGenerated * VACACIONES_RATE - vacationDaysTakenDeduction).coerceAtLeast(0.0))
        val calcIndemnizacion = computeArt45Indemnizacion(benefitBaseMonthly, seniorityDays)

        val effectiveAguinaldo = overrideForYear?.aguinaldoOverrideAmount ?: calcAguinaldo
        val effectiveVacaciones = overrideForYear?.vacacionesOverrideAmount ?: calcVacaciones
        val hasManualOverride = overrideForYear?.aguinaldoOverrideAmount != null ||
            overrideForYear?.vacacionesOverrideAmount != null

        return HrUserEarningsToDate(
            user = user,
            assignedBooths = assignedBooths,
            dailyWageEquivalent = roundMoney(dailyWageEq),
            monthlySalaryEquivalent = roundMoney(monthlySalaryEq),
            workedDraws = workedDraws.sortedWith(compareByDescending<HrDrawActivityRow> { it.dateKey }.thenBy { it.shiftSlot.index }),
            nonWorkedDrawsWithSales = nonWorkedDraws.sortedWith(compareByDescending<HrDrawActivityRow> { it.dateKey }.thenBy { it.shiftSlot.index }),
            appliedHolidays = appliedHolidays,
            totalSalesRegistered = roundMoney(workedDraws.sumOf { it.salesAmount }),
            totalBaseOrCommissionGenerated = roundMoney(totalBaseOrCommission),
            totalHolidayPayGenerated = roundMoney(totalHolidayPay),
            totalNonWorkedDeductions = roundMoney(totalNonWorkedDeductions),
            activeLoanBalance = roundMoney(activeLoanBalance),
            activeLoanInstallment = roundMoney(activeLoanInstallment),
            totalPayGeneratedToDate = roundMoney(totalPayGenerated),
            seniorityDays = seniorityDays,
            calculatedAguinaldo = calcAguinaldo,
            calculatedVacaciones = calcVacaciones,
            calculatedIndemnizacion = calcIndemnizacion,
            effectiveAguinaldo = roundMoney(effectiveAguinaldo),
            effectiveVacaciones = roundMoney(effectiveVacaciones),
            hasManualBenefitOverride = hasManualOverride,
            totalBenefitsAccumulatedToDate = roundMoney(effectiveAguinaldo + effectiveVacaciones + calcIndemnizacion),
            shift1Equivalent = shift1Eq,
            shift2Equivalent = shift2Eq,
            shift3Equivalent = shift3Eq,
            nonWorkedCoveredCount = coveredRows.size,
            nonWorkedNobodySoldCount = nobodyRows.size,
            totalCoveredByOthersDeduction = roundMoney(totalCoveredDeduction),
            totalNobodySoldDeduction = roundMoney(totalNobodyDeduction),
            totalCoveringUsersEarnedAmount = roundMoney(totalCoveringEarned)
        )
    }

    private fun enumerateDateKeysBetween(
        startDateKey: String,
        endDateKey: String,
        timeZone: TimeZone,
        maxDays: Int = 90
    ): List<String> {
        val startMs = parseDateKeyToStartMillis(startDateKey, timeZone) ?: return emptyList()
        val endMs = parseDateKeyToStartMillis(endDateKey, timeZone) ?: return emptyList()
        if (endMs < startMs) return emptyList()
        val result = mutableListOf<String>()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startMs }
        var steps = 0
        while (cal.timeInMillis <= endMs && steps < maxDays) {
            result.add(dayKeyOf(cal.timeInMillis, timeZone))
            cal.add(Calendar.DAY_OF_MONTH, 1)
            steps++
        }
        return result
    }

    /**
     * Builds monthly income and proportional cumulative benefits history for [year] (or a specific [monthFilter]).
     */
    fun buildMonthlyIncomeBenefitsHistory(
        user: UserEntity,
        year: Int,
        monthFilter: Int?, // null = all 12 months up to current month in year
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<HrMonthlyIncomeRow> {
        val currentYear = yearOf(serverNowMillis, timeZone)
        val currentMonth = monthOf(serverNowMillis, timeZone)
        val startYear = yearOf(user.effectiveStartDateMillis, timeZone)
        val startMonth = monthOf(user.effectiveStartDateMillis, timeZone)

        val maxMonth = when {
            year < currentYear -> 12
            year == currentYear -> currentMonth
            else -> 0
        }
        val minMonth = when {
            year > startYear -> 1
            year == startYear -> startMonth
            else -> 13
        }
        if (maxMonth < minMonth) return emptyList()

        val monthsToBuild = if (monthFilter != null) {
            if (monthFilter in minMonth..maxMonth) listOf(monthFilter) else emptyList()
        } else {
            (minMonth..maxMonth).toList()
        }

        val rows = mutableListOf<HrMonthlyIncomeRow>()
        var cumulativeBenefits = 0.0

        for (month in minMonth..maxMonth) {
            val calStart = Calendar.getInstance(timeZone).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val calEnd = Calendar.getInstance(timeZone).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            val mStart = max(calStart.timeInMillis, user.effectiveStartDateMillis)
            val mEnd = minOf(calEnd.timeInMillis, serverNowMillis)
            if (mEnd < mStart) continue

            val snapshot = computeUserEarningsAndShiftsToDate(
                user = user,
                allBooths = allBooths,
                allDraws = allDraws,
                allTickets = allTickets,
                allUsers = allUsers,
                nonWorkedShifts = nonWorkedShifts,
                substituteShifts = substituteShifts,
                internalLoans = internalLoans,
                holidays = holidays,
                benefitOverrides = benefitOverrides,
                asOfMillis = mEnd,
                rangeStartMillis = mStart,
                timeZone = timeZone
            )

            val receiptsInMonth = payrollReceipts.filter { r ->
                r.tenantId == user.tenantId &&
                    r.employeeId == user.id &&
                    r.createdAt in calStart.timeInMillis..calEnd.timeInMillis
            }.sumOf { it.netPayable }

            val netGen = snapshot.totalPayGeneratedToDate
            val mAguinaldo = roundMoney(netGen * AGUINALDO_RATE)
            val mVacaciones = roundMoney(netGen * VACACIONES_RATE)
            val mIndem = roundMoney(netGen * INDEMNIZACION_RATE)
            cumulativeBenefits = roundMoney(cumulativeBenefits + mAguinaldo + mVacaciones + mIndem)

            if (month in monthsToBuild) {
                rows.add(
                    HrMonthlyIncomeRow(
                        year = year,
                        month = month,
                        monthLabelEs = MONTH_NAMES_ES[month - 1],
                        workedDrawsCount = snapshot.workedDraws.size,
                        nonWorkedDrawsCount = snapshot.nonWorkedDrawsWithSales.size,
                        salesAmount = snapshot.totalSalesRegistered,
                        baseOrCommissionPay = snapshot.totalBaseOrCommissionGenerated,
                        holidayPay = snapshot.totalHolidayPayGenerated,
                        nonWorkedDeductions = snapshot.totalNonWorkedDeductions,
                        payrollReceiptsTotal = roundMoney(receiptsInMonth),
                        netGeneratedPay = netGen,
                        monthlyAguinaldoAccrual = mAguinaldo,
                        monthlyVacacionesAccrual = mVacaciones,
                        monthlyIndemnizacionAccrual = mIndem,
                        cumulativeBenefitsTotal = cumulativeBenefits
                    )
                )
            }
        }
        return rows.sortedByDescending { it.month }
    }

    /**
     * Computes user analytics over an arbitrary date range: average sales, attendance %, and net profit generated.
     */
    fun buildUserAnalytics(
        users: List<UserEntity>,
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        attendanceLogs: List<AttendanceLogEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        startMillis: Long,
        endMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<HrUserAnalyticsRow> {
        val safeStart = minOf(startMillis, endMillis)
        val safeEnd = maxOf(startMillis, endMillis)

        return users.map { user ->
            val snapshot = computeUserEarningsAndShiftsToDate(
                user = user,
                allBooths = allBooths,
                allDraws = allDraws,
                allTickets = allTickets,
                allUsers = users,
                nonWorkedShifts = nonWorkedShifts,
                substituteShifts = substituteShifts,
                internalLoans = internalLoans,
                holidays = holidays,
                benefitOverrides = benefitOverrides,
                asOfMillis = safeEnd,
                rangeStartMillis = safeStart,
                timeZone = timeZone
            )

            val assignedBoothIds = snapshot.assignedBooths.map { it.id }.toSet()
            val workedCount = snapshot.workedDraws.size
            val nonWorkedCount = snapshot.nonWorkedDrawsWithSales.size
            val activeDays = snapshot.workedDraws.map { it.dateKey }.toSet().size

            val bioLogs = attendanceLogs.filter {
                it.tenantId == user.tenantId && it.userId == user.id && it.checkInTs in safeStart..safeEnd
            }

            val totalExpectedShifts = workedCount + nonWorkedCount
            val attendancePct = when {
                totalExpectedShifts > 0 -> (workedCount.toDouble() / totalExpectedShifts.toDouble()) * 100.0
                bioLogs.isNotEmpty() -> {
                    val onTime = bioLogs.count { it.punctualityStatus.contains("TIEMPO", ignoreCase = true) }
                    (onTime.toDouble() / bioLogs.size.toDouble()) * 100.0
                }
                else -> if (user.isActive && !user.isLiquidated) 100.0 else 0.0
            }

            val prizesInRange = winningNumberSales.filter { w ->
                w.tenantId == user.tenantId &&
                    w.drawDateMillis in safeStart..safeEnd &&
                    when (user.roleEnum) {
                        UserRole.ADMINISTRATOR -> w.boothId in assignedBoothIds
                        UserRole.SELLER, UserRole.ROTATOR -> w.sellerId == user.id
                        else -> false
                    }
            }.sumOf { it.prizeAmount }

            val totalSales = snapshot.totalSalesRegistered
            val avgPerDraw = if (workedCount > 0) totalSales / workedCount else 0.0
            val avgPerDay = if (activeDays > 0) totalSales / activeDays else 0.0
            val netProfit = totalSales - prizesInRange - snapshot.totalPayGeneratedToDate

            val boothLabel = snapshot.assignedBooths.joinToString(", ") { it.name }
                .ifBlank { user.assignedBoothName.ifBlank { user.roleEnum.labelEs } }

            HrUserAnalyticsRow(
                user = user,
                boothLabel = boothLabel,
                workedDrawsCount = workedCount,
                nonWorkedDrawsCount = nonWorkedCount,
                activeDaysCount = activeDays,
                biometricCheckInsCount = bioLogs.size,
                attendancePct = roundMoney(attendancePct),
                totalSales = roundMoney(totalSales),
                averageSalePerDraw = roundMoney(avgPerDraw),
                averageSalePerDay = roundMoney(avgPerDay),
                totalPrizesInPeriod = roundMoney(prizesInRange),
                userGeneratedPay = snapshot.totalPayGeneratedToDate,
                netProfitGenerated = roundMoney(netProfit)
            )
        }.sortedByDescending { it.totalSales }
    }

    /**
     * Checks whether [startDateKey]..[endDateKey] matches or overlaps any already-generated payroll run
     * in the same [category] (optionally excluding [excludeRunId] when Gerencia/Dueño edits a saved run).
     */
    fun findOverlappingPayrollRuns(
        category: HrPayrollCategory,
        startDateKey: String,
        endDateKey: String,
        existingRuns: List<HrPayrollRunEntity>,
        timeZone: TimeZone = TimeZone.getDefault(),
        excludeRunId: String? = null
    ): List<HrPayrollRunEntity> {
        val newStart = parseDateKeyToStartMillis(startDateKey.trim(), timeZone) ?: return emptyList()
        val newEnd = parseDateKeyToEndMillis(endDateKey.trim(), timeZone) ?: return emptyList()
        if (newStart > newEnd) return emptyList()
        return existingRuns.filter { run ->
            if (excludeRunId != null && run.id == excludeRunId) return@filter false
            if (run.categoryEnum != category) return@filter false
            val existingStart = parseDateKeyToStartMillis(run.startDateKey.trim(), timeZone) ?: return@filter false
            val existingEnd = parseDateKeyToEndMillis(run.endDateKey.trim(), timeZone) ?: return@filter false
            newStart <= existingEnd && existingStart <= newEnd
        }.sortedByDescending { it.startDateKey }
    }

    /**
     * Computes an exact Weekly / Biweekly / Monthly batch payroll run for the selected [category]
     * strictly for Fixed-Salary (Pago Fijo) active users, evaluating any Management-recorded
     * absences for Administrators & Cashiers, AND computing the exact benefits reserve to set aside
     * from Caja into Caja de Liquidación.
     */
    fun computePayrollRun(
        category: HrPayrollCategory = HrPayrollCategory.OPERATIONAL,
        frequency: HrPayrollFrequency,
        startDateKey: String,
        endDateKey: String,
        users: List<UserEntity>,
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        staffAbsences: List<HrStaffAbsenceEntity> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): HrPayrollRunComputation {
        val startMillis = parseDateKeyToStartMillis(startDateKey, timeZone) ?: 0L
        val endMillis = parseDateKeyToEndMillis(endDateKey, timeZone) ?: System.currentTimeMillis()
        // Strictly include Pago Fijo (CompensationType.FIXED) active non-liquidated users in Payroll
        val eligibleUsers = users.filter {
            it.isActive &&
                !it.isLiquidated &&
                it.roleEnum in category.includedRoles &&
                it.compEnum == CompensationType.FIXED
        }

        val lines = eligibleUsers.map { user ->
            val snapshot = computeUserEarningsAndShiftsToDate(
                user = user,
                allBooths = allBooths,
                allDraws = allDraws,
                allTickets = allTickets,
                allUsers = users,
                nonWorkedShifts = nonWorkedShifts,
                substituteShifts = substituteShifts,
                internalLoans = internalLoans,
                holidays = holidays,
                benefitOverrides = benefitOverrides,
                asOfMillis = endMillis,
                rangeStartMillis = startMillis,
                timeZone = timeZone
            )

            // Evaluate Management-recorded absence days for non-seller Fixed-Salary staff (Administrator / Cashier)
            val userStaffAbsences = if (!user.roleEnum.isStandardSeller) {
                staffAbsences.filter { abs ->
                    abs.tenantId == user.tenantId &&
                        abs.userId == user.id &&
                        abs.absenceDateKey >= startDateKey &&
                        abs.absenceDateKey <= endDateKey
                }
            } else {
                emptyList()
            }
            val dailyWageEq = resolveDailyWageEquivalent(user)
            val staffAbsenceDeduction = roundMoney(
                userStaffAbsences.sumOf { abs ->
                    if (abs.dailySalaryDeduction > 0.0) abs.dailySalaryDeduction else dailyWageEq
                }
            )

            val gross = (snapshot.totalBaseOrCommissionGenerated - staffAbsenceDeduction).coerceAtLeast(0.0)
            val holidayBonus = snapshot.totalHolidayPayGenerated
            val loanDed = snapshot.activeLoanInstallment.coerceAtMost(gross + holidayBonus)
            val netPay = (gross + holidayBonus - loanDed).coerceAtLeast(0.0)

            // Statutory reserve to segregate from Caja -> Caja de Liquidación
            val reserveBase = (gross + holidayBonus).coerceAtLeast(0.0)
            val isReserveEligible = user.roleEnum != UserRole.ROTATOR
            val agRes = if (isReserveEligible) roundMoney(reserveBase * AGUINALDO_RATE) else 0.0
            val vacRes = if (isReserveEligible) roundMoney(reserveBase * VACACIONES_RATE) else 0.0
            val indRes = if (isReserveEligible) roundMoney(reserveBase * INDEMNIZACION_RATE) else 0.0
            val totalRes = roundMoney(agRes + vacRes + indRes)

            val boothLabel = snapshot.assignedBooths.joinToString(", ") { it.name }
                .ifBlank { user.assignedBoothName.ifBlank { user.roleEnum.labelEs } }

            HrPayrollRunLine(
                user = user,
                boothLabel = boothLabel,
                workedDrawsCount = snapshot.workedDraws.size,
                nonWorkedDrawsCount = if (user.roleEnum.isStandardSeller) {
                    snapshot.nonWorkedDrawsWithSales.size
                } else {
                    userStaffAbsences.size
                },
                grossSalaryOrCommission = roundMoney(gross),
                holidayBonus = roundMoney(holidayBonus),
                nonWorkedDeductions = if (user.roleEnum.isStandardSeller) {
                    snapshot.totalNonWorkedDeductions
                } else {
                    staffAbsenceDeduction
                },
                loanDeduction = roundMoney(loanDed),
                netPayable = roundMoney(netPay),
                aguinaldoReserve = agRes,
                vacacionesReserve = vacRes,
                indemnizacionReserve = indRes,
                totalLiquidationReserve = totalRes
            )
        }.sortedByDescending { it.netPayable }

        val totalNet = roundMoney(lines.sumOf { it.netPayable })
        val totalReserve = roundMoney(lines.sumOf { it.totalLiquidationReserve })
        val periodLabel = "Nómina ${category.labelEs} • ${frequency.labelEs} ($startDateKey al $endDateKey)"
        return HrPayrollRunComputation(
            category = category,
            frequency = frequency,
            periodLabel = periodLabel,
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            lines = lines,
            totalGrossEarned = roundMoney(lines.sumOf { it.grossSalaryOrCommission + it.holidayBonus }),
            totalHolidayPay = roundMoney(lines.sumOf { it.holidayBonus }),
            totalDeductions = roundMoney(lines.sumOf { it.loanDeduction }),
            totalNetPayable = totalNet,
            totalAguinaldoReserve = roundMoney(lines.sumOf { it.aguinaldoReserve }),
            totalVacacionesReserve = roundMoney(lines.sumOf { it.vacacionesReserve }),
            totalIndemnizacionReserve = roundMoney(lines.sumOf { it.indemnizacionReserve }),
            totalLiquidationCajaReserve = totalReserve,
            totalCajaDeducted = roundMoney(totalNet + totalReserve)
        )
    }

    /**
     * Computes full contract liquidation preview for [user] using an editable [terminationDateMillis].
     *
     * Calculation basis:
     * 1. Average of paid salaries (from settled payroll receipts and saved payroll runs covering the user)
     *    combined with unpaid generated earnings up to [terminationDateMillis].
     * 2. Pending unpaid earnings computed from the day after the last paid payroll/receipt up to termination date.
     * 3. Proportional Aguinaldo and Vacaciones computed from the day after each benefit's last settlement
     *    (or hire date if never settled) using the combined average daily salary base.
     * 4. Art. 45 Indemnización (when motive includes severance) computed on the combined average monthly salary base.
     * 5. Configurable loan cancellation discount (total or partial cancellation of approved active loans).
     */
    fun computeLiquidationPreview(
        user: UserEntity,
        terminationDateMillis: Long,
        motive: HrLiquidationMotive,
        otherDeductions: Double,
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        hrPayrollRuns: List<HrPayrollRunEntity> = emptyList(),
        benefitSettlements: List<HrBenefitSettlementEntity> = emptyList(),
        staffAbsences: List<HrStaffAbsenceEntity> = emptyList(),
        rotatorAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
        applyLoanCancellationDiscount: Boolean = true,
        customLoanDeductionAmount: Double? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): HrLiquidationPreview {
        val hireMillis = user.effectiveStartDateMillis
        val safeTermMillis = max(hireMillis, terminationDateMillis)
        val hireDateKey = dayKeyOf(hireMillis, timeZone)
        val termDateKey = dayKeyOf(safeTermMillis, timeZone)
        val hireStartMillis = parseDateKeyToStartMillis(hireDateKey, timeZone) ?: hireMillis

        // 1) Gather PAID SALARIES (salarios cancelados): individual LIQUIDADO receipts + saved payroll runs covering user
        val settledReceipts = payrollReceipts.filter {
            it.tenantId == user.tenantId &&
                it.employeeId == user.id &&
                it.statusEnum == PayrollStatus.LIQUIDADO &&
                !it.periodLabel.startsWith("Liquidación Final", ignoreCase = true)
        }
        var paidPeriodsCount = settledReceipts.size
        var paidSalariesTotal = settledReceipts.sumOf {
            (it.baseSalary + it.commissions + it.holidayAndBonus + it.substituteCredits - it.shiftDeductions)
                .coerceAtLeast(0.0)
        }
        var paidDaysTotal = settledReceipts.sumOf { it.daysWorked.coerceAtLeast(1) }
        var lastPaidDateKey: String? = settledReceipts
            .maxOfOrNull { it.createdAt }
            ?.let { dayKeyOf(it, timeZone) }

        val coveringRuns = hrPayrollRuns.filter { run ->
            run.tenantId == user.tenantId &&
                user.compEnum == CompensationType.FIXED &&
                user.roleEnum in run.categoryEnum.includedRoles &&
                run.endDateKey >= hireDateKey &&
                run.startDateKey <= termDateKey
        }.sortedBy { it.startDateKey }

        coveringRuns.forEach { run ->
            val clippedStartKey = if (run.startDateKey < hireDateKey) hireDateKey else run.startDateKey
            val clippedEndKey = if (run.endDateKey > termDateKey) termDateKey else run.endDateKey
            if (clippedStartKey <= clippedEndKey) {
                val runStartMs = parseDateKeyToStartMillis(clippedStartKey, timeZone) ?: hireStartMillis
                val runEndMs = parseDateKeyToEndMillis(clippedEndKey, timeZone) ?: safeTermMillis
                val runSnap = computeUserEarningsAndShiftsToDate(
                    user = user,
                    allBooths = allBooths,
                    allDraws = allDraws,
                    allTickets = allTickets,
                    allUsers = allUsers,
                    nonWorkedShifts = nonWorkedShifts,
                    substituteShifts = substituteShifts,
                    internalLoans = internalLoans,
                    holidays = holidays,
                    benefitOverrides = benefitOverrides,
                    asOfMillis = runEndMs,
                    rangeStartMillis = runStartMs,
                    timeZone = timeZone,
                    rotatorAssignments = rotatorAssignments
                )
                val dailyEq = resolveDailyWageEquivalent(user)
                val absDed = if (!user.roleEnum.isStandardSeller) {
                    staffAbsences.filter { abs ->
                        abs.tenantId == user.tenantId &&
                            abs.userId == user.id &&
                            abs.absenceDateKey >= clippedStartKey &&
                            abs.absenceDateKey <= clippedEndKey
                    }.sumOf { abs -> if (abs.dailySalaryDeduction > 0.0) abs.dailySalaryDeduction else dailyEq }
                } else 0.0
                val earnedInRun = (runSnap.totalBaseOrCommissionGenerated - absDed + runSnap.totalHolidayPayGenerated)
                    .coerceAtLeast(0.0)
                val daysInRun = daysBetweenInclusive(clippedStartKey, clippedEndKey, timeZone).coerceAtLeast(1)
                paidPeriodsCount += 1
                paidSalariesTotal += earnedInRun
                paidDaysTotal += daysInRun
                if (lastPaidDateKey == null || clippedEndKey > lastPaidDateKey!!) {
                    lastPaidDateKey = clippedEndKey
                }
            }
        }

        val avgPaidDaily = if (paidDaysTotal > 0) paidSalariesTotal / paidDaysTotal.toDouble() else 0.0
        val avgPaidMonthly = roundMoney(avgPaidDaily * 30.0)

        // 2) Compute UNPAID GENERATED EARNINGS TO DATE (generado sin pagar hasta la fecha de baja)
        val unpaidStartDateKey = if (lastPaidDateKey != null) {
            nextDayKey(lastPaidDateKey!!, timeZone)
        } else {
            hireDateKey
        }
        val unpaidStartMs = parseDateKeyToStartMillis(unpaidStartDateKey, timeZone) ?: hireStartMillis
        val hasUnpaidPeriod = unpaidStartDateKey <= termDateKey
        val unpaidDaysCount = if (hasUnpaidPeriod) {
            daysBetweenInclusive(unpaidStartDateKey, termDateKey, timeZone)
        } else 0

        val dailyWageEq = resolveDailyWageEquivalent(user)
        val (pendingSalary, holidayPay, unpaidBooths) = if (hasUnpaidPeriod) {
            val pendingSnapshot = computeUserEarningsAndShiftsToDate(
                user = user,
                allBooths = allBooths,
                allDraws = allDraws,
                allTickets = allTickets,
                allUsers = allUsers,
                nonWorkedShifts = nonWorkedShifts,
                substituteShifts = substituteShifts,
                internalLoans = internalLoans,
                holidays = holidays,
                benefitOverrides = benefitOverrides,
                asOfMillis = safeTermMillis,
                rangeStartMillis = unpaidStartMs,
                timeZone = timeZone,
                rotatorAssignments = rotatorAssignments
            )
            val unpaidStaffAbsDed = if (!user.roleEnum.isStandardSeller) {
                staffAbsences.filter { abs ->
                    abs.tenantId == user.tenantId &&
                        abs.userId == user.id &&
                        abs.absenceDateKey >= unpaidStartDateKey &&
                        abs.absenceDateKey <= termDateKey
                }.sumOf { abs -> if (abs.dailySalaryDeduction > 0.0) abs.dailySalaryDeduction else dailyWageEq }
            } else 0.0
            Triple(
                (pendingSnapshot.totalBaseOrCommissionGenerated - unpaidStaffAbsDed).coerceAtLeast(0.0),
                pendingSnapshot.totalHolidayPayGenerated,
                pendingSnapshot.assignedBooths
            )
        } else {
            val assignedBooths = allBooths.filter { b ->
                b.tenantId == user.tenantId && (b.assignedSellerId == user.id || b.id == user.assignedBoothId)
            }
            Triple(0.0, 0.0, assignedBooths)
        }
        val unpaidGeneratedTotal = (pendingSalary + holidayPay).coerceAtLeast(0.0)

        // 3) Combined Liquidation Calculation Base = Average of Paid Salaries + Unpaid Generated to Date
        val (calcBaseDailyRaw, sourceLabel) = when {
            paidDaysTotal > 0 && unpaidDaysCount > 0 -> {
                val combinedDaily = (paidSalariesTotal + unpaidGeneratedTotal) / (paidDaysTotal + unpaidDaysCount).toDouble()
                combinedDaily to "Promedio de $paidPeriodsCount salario(s) cancelado(s) + generado sin pagar ($unpaidDaysCount día(s))"
            }
            paidDaysTotal > 0 -> {
                avgPaidDaily to "Promedio de $paidPeriodsCount salario(s) cancelado(s)"
            }
            unpaidDaysCount > 0 && unpaidGeneratedTotal > 0.0 -> {
                (unpaidGeneratedTotal / unpaidDaysCount.toDouble()) to
                    "Generado sin pagar hasta la fecha ($unpaidDaysCount día(s))"
            }
            else -> {
                dailyWageEq to "Salario base contractual asignado"
            }
        }
        val calcBaseDaily = calcBaseDailyRaw.coerceAtLeast(0.0)
        val calcBaseMonthly = roundMoney(calcBaseDaily * 30.0)

        // 4) Seniority & Proportional Benefits (respecting prior Aguinaldo / Vacaciones settlements)
        val seniorityDays = daysBetweenInclusive(hireDateKey, termDateKey, timeZone)
        val userSettlements = benefitSettlements
            .filter { it.tenantId == user.tenantId && it.userId == user.id }
            .sortedWith(compareByDescending<HrBenefitSettlementEntity> { it.periodEndDateKey }.thenByDescending { it.createdAt })
        val lastAgSettlement = userSettlements.firstOrNull { it.benefitTypeEnum.includesAguinaldo }
        val lastVacSettlement = userSettlements.firstOrNull { it.benefitTypeEnum.includesVacaciones }

        val agStartDateKey = lastAgSettlement?.let { nextDayKey(it.periodEndDateKey, timeZone) } ?: hireDateKey
        val vacStartDateKey = lastVacSettlement?.let { nextDayKey(it.periodEndDateKey, timeZone) } ?: hireDateKey
        val agElapsedDays = daysBetweenInclusive(agStartDateKey, termDateKey, timeZone)
        val vacElapsedDays = daysBetweenInclusive(vacStartDateKey, termDateKey, timeZone)

        val currentYear = yearOf(safeTermMillis, timeZone)
        val overrideForYear = benefitOverrides.firstOrNull {
            it.tenantId == user.tenantId && it.userId == user.id && it.year == currentYear
        }
        val vacDaysTakenDed = if (overrideForYear != null && overrideForYear.vacacionesDaysTaken > 0.0) {
            overrideForYear.vacacionesDaysTaken * calcBaseDaily
        } else 0.0

        val calcAguinaldo = roundMoney(calcBaseDaily * agElapsedDays * AGUINALDO_RATE)
        val calcVacaciones = roundMoney((calcBaseDaily * vacElapsedDays * VACACIONES_RATE - vacDaysTakenDed).coerceAtLeast(0.0))
        val aguinaldo = overrideForYear?.aguinaldoOverrideAmount ?: calcAguinaldo
        val vacaciones = overrideForYear?.vacacionesOverrideAmount ?: calcVacaciones
        val indemnizacion = if (motive.includesSeverance) {
            computeArt45Indemnizacion(calcBaseMonthly, seniorityDays)
        } else 0.0

        // 5) Active Approved Internal Loans & Configurable Loan Cancellation Discount
        val activeLoans = internalLoans.filter { loan ->
            loan.tenantId == user.tenantId &&
                loan.employeeId == user.id &&
                loan.statusEnum == ApprovalStatus.APPROVED &&
                loan.remainingBalance > 0.01
        }.sortedBy { it.createdAt }
        val totalActiveLoanBalance = roundMoney(activeLoans.sumOf { it.remainingBalance })
        val loanDed = if (!applyLoanCancellationDiscount || totalActiveLoanBalance <= 0.0) {
            0.0
        } else {
            val requested = customLoanDeductionAmount ?: totalActiveLoanBalance
            roundMoney(requested.coerceIn(0.0, totalActiveLoanBalance))
        }
        val cleanOtherDed = otherDeductions.coerceAtLeast(0.0)

        val gross = roundMoney(pendingSalary + holidayPay + aguinaldo + vacaciones + indemnizacion)
        val net = roundMoney((gross - loanDed - cleanOtherDed).coerceAtLeast(0.0))

        val boothName = unpaidBooths.joinToString(", ") { it.name }
            .ifBlank { user.assignedBoothName.ifBlank { "Sin puesto asignado" } }

        return HrLiquidationPreview(
            user = user,
            boothName = boothName,
            hireDateMillis = hireMillis,
            terminationDateMillis = safeTermMillis,
            seniorityDays = seniorityDays,
            seniorityLabel = formatSeniorityLabel(seniorityDays),
            motive = motive,
            pendingSalaryAmount = roundMoney(pendingSalary),
            holidayPayAmount = roundMoney(holidayPay),
            aguinaldoAmount = roundMoney(aguinaldo),
            vacacionesAmount = roundMoney(vacaciones),
            indemnizacionAmount = roundMoney(indemnizacion),
            loanDeductionAmount = roundMoney(loanDed),
            otherDeductionsAmount = roundMoney(cleanOtherDed),
            grossLiquidationTotal = gross,
            netLiquidationTotal = net,
            paidSalariesCount = paidPeriodsCount,
            paidSalariesTotal = roundMoney(paidSalariesTotal),
            averagePaidMonthlySalary = avgPaidMonthly,
            averagePaidDailySalary = roundMoney(avgPaidDaily),
            unpaidStartDateKey = unpaidStartDateKey,
            unpaidEndDateKey = termDateKey,
            unpaidDaysCount = unpaidDaysCount,
            calculationBaseMonthlySalary = calcBaseMonthly,
            calculationBaseDailySalary = roundMoney(calcBaseDaily),
            calculationBaseSourceLabel = sourceLabel,
            activeLoans = activeLoans,
            totalActiveLoanBalance = totalActiveLoanBalance,
            applyLoanCancellationDiscount = applyLoanCancellationDiscount,
            aguinaldoStartDateKey = agStartDateKey,
            vacacionesStartDateKey = vacStartDateKey
        )
    }

    /**
     * Generates official printable / shareable Liquidation Report & Signed Receipt ("Recibido de Conformidad").
     */
    fun buildLiquidationInvoiceLines(
        record: HrContractLiquidationEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val idDisplay = record.userIdNumber.ifBlank { "No registrada" }
        val termDateDisplay = displayDateOf(record.terminationDateMillis, timeZone)
        val hireDateDisplay = displayDateOf(record.hireDateMillis, timeZone)
        return listOf(
            "FOLIO OFICIAL: ${record.folioNumber}",
            "TIPO DOC: REPORTE DE LIQUIDACION Y RECIBIDO",
            "================================",
            "DATOS DEL LIQUIDADO:",
            "Nombre: ${record.userFullName}",
            "Cedula: $idDisplay",
            "Usuario: @${record.username}",
            "WhatsApp: ${record.userWhatsapp.ifBlank { "N/D" }}",
            "Cargo/Tipo: ${record.roleEnum.labelEs}",
            "Modalidad: ${record.compEnum.labelEs}",
            "Puesto: ${record.boothName}",
            "--------------------------------",
            "DATOS LABORALES:",
            "Fecha Inicio: $hireDateDisplay",
            "Fecha Baja: $termDateDisplay",
            "Antiguedad: ${formatSeniorityLabel(record.seniorityDays)}",
            "Motivo: ${record.motiveEnum.labelEs}",
            "--------------------------------",
            "DESGLOSE DE LIQUIDACION:",
            "Salario/Comis. sin pagar: ${formatNetCurrency("C$", record.pendingSalaryAmount)}",
            "Pago de Feriados: ${formatNetCurrency("C$", record.holidayPayAmount)}",
            "Aguinaldo proporcional: ${formatNetCurrency("C$", record.aguinaldoAmount)}",
            "Vacaciones proporcionales: ${formatNetCurrency("C$", record.vacacionesAmount)}",
            "Indemnizacion (Art. 45): ${formatNetCurrency("C$", record.indemnizacionAmount)}",
            "SUBTOTAL BRUTO: ${formatNetCurrency("C$", record.grossLiquidationTotal)}",
            "Desc. Cancelacion Prestamos: -${formatNetCurrency("C$", record.loanDeductionAmount)}",
            "Otras Deducciones: -${formatNetCurrency("C$", record.otherDeductionsAmount)}",
            "================================",
            "TOTAL NETO RECIBIDO: ${formatNetCurrency("C$", record.netLiquidationTotal)}",
            "================================",
            "CONSTANCIA DE RECIBIDO CONFORME:",
            "Yo, ${record.userFullName}, con Cedula No. $idDisplay,",
            "hago constar que he recibido a mi entera satisfaccion",
            "la suma neta de ${formatNetCurrency("C$", record.netLiquidationTotal)}",
            "en concepto de liquidacion final de contrato laboral,",
            "incluyendo cancelacion de prestamos y prestaciones de ley,",
            "dando por finiquitada toda obligacion al $termDateDisplay.",
            if (record.notes.isNotBlank()) "Observaciones: ${record.notes}" else "Afectacion: Prestamos, Fondo Liq. y Nomina actualizados.",
            "--------------------------------",
            "Procesado por: ${record.processedByName} (${record.processedByRole})",
            " ",
            " ",
            "________________________________",
            "RECIBI CONFORME (LIQUIDADO)",
            "${record.userFullName}",
            "Cedula: $idDisplay",
            " ",
            " ",
            "________________________________",
            "ENTREGADO POR (RR.HH. / GERENCIA)",
            "${record.processedByName} (${record.processedByRole})"
        )
    }

    /**
     * Default full-year Nicaragua national holidays template that HR can load in 1 tap and customize.
     */
    fun defaultNicaraguaHolidaysForYear(year: Int): List<Pair<String, String>> = listOf(
        "$year-01-01" to "Año Nuevo",
        "$year-04-02" to "Jueves Santo",
        "$year-04-03" to "Viernes Santo",
        "$year-05-01" to "Día Internacional de los Trabajadores",
        "$year-05-30" to "Día de las Madres",
        "$year-07-19" to "Día Nacional de Julio",
        "$year-09-14" to "Batalla de San Jacinto",
        "$year-09-15" to "Día de la Independencia",
        "$year-12-08" to "Inmaculada Concepción de María",
        "$year-12-25" to "Navidad"
    )

    /**
     * Computes live accrued Aguinaldo and Vacaciones up to [asOfDateKey] based on:
     * 1. Average pay (average monthly/daily pay derived from settled payroll receipts, real earnings/commissions, or configured fixed salary).
     * 2. Elapsed time starting from the FIRST DAY AFTER the last day each benefit was liquidated
     *    (or the user's hire date if never previously liquidated).
     */
    fun computeAguinaldoAndVacacionesToDate(
        user: UserEntity,
        benefitSettlements: List<HrBenefitSettlementEntity>,
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        allUsers: List<UserEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        internalLoans: List<InternalLoanEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
        asOfMillis: Long = System.currentTimeMillis(),
        asOfDateKeyOverride: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): HrAguinaldoVacacionesAccrual {
        val effectiveAsOfKey = asOfDateKeyOverride?.trim()
            ?.takeIf { parseDateKeyToEndMillis(it, timeZone) != null }
            ?: dayKeyOf(asOfMillis, timeZone)
        val effectiveAsOfMillis = parseDateKeyToEndMillis(effectiveAsOfKey, timeZone) ?: asOfMillis
        val hireDateKey = dayKeyOf(user.effectiveStartDateMillis, timeZone)
        val hireDayStartMillis = parseDateKeyToStartMillis(hireDateKey, timeZone) ?: user.effectiveStartDateMillis

        val userSettlements = benefitSettlements
            .filter { it.tenantId == user.tenantId && it.userId == user.id }
            .sortedWith(compareByDescending<HrBenefitSettlementEntity> { it.periodEndDateKey }.thenByDescending { it.createdAt })

        val lastAguinaldoSettlement = userSettlements.firstOrNull { it.benefitTypeEnum.includesAguinaldo }
        val lastVacacionesSettlement = userSettlements.firstOrNull { it.benefitTypeEnum.includesVacaciones }

        val aguinaldoStartDateKey = if (lastAguinaldoSettlement != null) {
            nextDayKey(lastAguinaldoSettlement.periodEndDateKey, timeZone)
        } else {
            hireDateKey
        }
        val vacacionesStartDateKey = if (lastVacacionesSettlement != null) {
            nextDayKey(lastVacacionesSettlement.periodEndDateKey, timeZone)
        } else {
            hireDateKey
        }

        val aguinaldoStartMillis = parseDateKeyToStartMillis(aguinaldoStartDateKey, timeZone) ?: hireDayStartMillis
        val vacacionesStartMillis = parseDateKeyToStartMillis(vacacionesStartDateKey, timeZone) ?: hireDayStartMillis

        val aguinaldoElapsedDays = daysBetweenInclusive(aguinaldoStartDateKey, effectiveAsOfKey, timeZone)
        val vacacionesElapsedDays = daysBetweenInclusive(vacacionesStartDateKey, effectiveAsOfKey, timeZone)

        // Compute average pay (average daily / monthly pay)
        val lifetime = computeUserEarningsAndShiftsToDate(
            user = user,
            allBooths = allBooths,
            allDraws = allDraws,
            allTickets = allTickets,
            allUsers = allUsers,
            nonWorkedShifts = nonWorkedShifts,
            substituteShifts = substituteShifts,
            internalLoans = internalLoans,
            holidays = holidays,
            benefitOverrides = benefitOverrides,
            asOfMillis = max(hireDayStartMillis, effectiveAsOfMillis),
            rangeStartMillis = hireDayStartMillis,
            timeZone = timeZone,
            rotatorAssignments = rotatorAssignments
        )

        val userSettledReceipts = payrollReceipts.filter {
            it.tenantId == user.tenantId &&
                it.employeeId == user.id &&
                it.statusEnum == PayrollStatus.LIQUIDADO
        }
        val receiptTotalDays = userSettledReceipts.sumOf { it.daysWorked.coerceAtLeast(1) }
        val receiptTotalGross = userSettledReceipts.sumOf {
            (it.baseSalary + it.commissions + it.holidayAndBonus + it.substituteCredits).coerceAtLeast(0.0)
        }

        val contractDaily = resolveDailyWageEquivalent(user)
        val elapsedLifetimeDays = daysBetweenInclusive(hireDateKey, effectiveAsOfKey, timeZone).coerceAtLeast(1)

        val (avgDailyRaw, sourceLabel) = if (user.compEnum == CompensationType.FIXED) {
            when {
                receiptTotalDays > 0 && receiptTotalGross > 0.0 -> {
                    (receiptTotalGross / receiptTotalDays.toDouble()) to
                        "Promedio de pagos liquidados (${userSettledReceipts.size} recibos)"
                }
                user.roleEnum.isStandardSeller && lifetime.workedDraws.isNotEmpty() && lifetime.totalPayGeneratedToDate > 0.0 -> {
                    val distinctWorkedDays = lifetime.workedDraws.map { it.dateKey }.distinct().size.coerceAtLeast(1)
                    (lifetime.totalPayGeneratedToDate / distinctWorkedDays.toDouble()) to
                        "Promedio por días trabajados ($distinctWorkedDays días con turnos)"
                }
                else -> {
                    contractDaily to if (user.roleEnum.isStandardSeller) {
                        "Salario fijo asignado (base 3 turnos)"
                    } else {
                        "Salario fijo mensual asignado"
                    }
                }
            }
        } else {
            when {
                lifetime.totalPayGeneratedToDate > 0.0 -> {
                    (lifetime.totalPayGeneratedToDate / elapsedLifetimeDays.toDouble()) to
                        "Promedio de comisiones generadas ($elapsedLifetimeDays días)"
                }
                receiptTotalDays > 0 && receiptTotalGross > 0.0 -> {
                    (receiptTotalGross / receiptTotalDays.toDouble()) to
                        "Promedio de recibos liquidados (${userSettledReceipts.size})"
                }
                else -> {
                    0.0 to "Sin comisiones o pagos registrados aún"
                }
            }
        }

        val avgDaily = avgDailyRaw.coerceAtLeast(0.0)
        val avgMonthly = roundMoney(avgDaily * 30.0)

        // Proportional Aguinaldo (1/12 = 2.5 days per 30 days) & Vacaciones (1/12 = 2.5 days per 30 days)
        val agMonths = aguinaldoElapsedDays / 30.0
        val agEqDays = aguinaldoElapsedDays * AGUINALDO_RATE
        val agAmount = roundMoney(avgDaily * agEqDays)

        val vacMonths = vacacionesElapsedDays / 30.0
        val vacEqDays = vacacionesElapsedDays * VACACIONES_RATE
        val vacAmount = roundMoney(avgDaily * vacEqDays)

        return HrAguinaldoVacacionesAccrual(
            user = user,
            asOfDateKey = effectiveAsOfKey,
            asOfMillis = effectiveAsOfMillis,
            hireDateKey = hireDateKey,
            averageMonthlyPay = avgMonthly,
            averageDailyPay = roundMoney(avgDaily),
            payAverageSourceLabel = sourceLabel,
            lastAguinaldoSettledEndDateKey = lastAguinaldoSettlement?.periodEndDateKey,
            lastAguinaldoSettlementFolio = lastAguinaldoSettlement?.folioNumber,
            aguinaldoStartDateKey = aguinaldoStartDateKey,
            aguinaldoStartMillis = aguinaldoStartMillis,
            aguinaldoElapsedDays = aguinaldoElapsedDays,
            aguinaldoElapsedMonths = agMonths,
            aguinaldoEquivalentDays = roundMoney(agEqDays),
            aguinaldoGeneratedAmount = agAmount,
            lastVacacionesSettledEndDateKey = lastVacacionesSettlement?.periodEndDateKey,
            lastVacacionesSettlementFolio = lastVacacionesSettlement?.folioNumber,
            vacacionesStartDateKey = vacacionesStartDateKey,
            vacacionesStartMillis = vacacionesStartMillis,
            vacacionesElapsedDays = vacacionesElapsedDays,
            vacacionesElapsedMonths = vacMonths,
            vacacionesEquivalentDays = roundMoney(vacEqDays),
            vacacionesGeneratedAmount = vacAmount,
            combinedGeneratedAmount = roundMoney(agAmount + vacAmount),
            settlementsHistory = userSettlements
        )
    }

    /**
     * Generates printable thermal voucher lines for a saved Aguinaldo / Vacaciones settlement.
     */
    fun buildBenefitSettlementReceiptLines(
        record: HrBenefitSettlementEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val nextStart = nextDayKey(record.periodEndDateKey, timeZone)
        return buildList {
            add("FOLIO: ${record.folioNumber}")
            add("CONCEPTO: ${record.benefitTypeEnum.labelEs}")
            add("COLABORADOR: ${record.userFullName}")
            add("USUARIO: @${record.username} (${record.roleEnum.labelEs})")
            add("--------------------------------")
            add("PERIODO LIQUIDADO:")
            add("  Desde: ${formatDisplayDateKey(record.periodStartDateKey, timeZone)}")
            add("  Hasta: ${formatDisplayDateKey(record.periodEndDateKey, timeZone)}")
            add("  Días transcurridos: ${record.daysSettled} días")
            add("  Nuevo conteo desde: ${formatDisplayDateKey(nextStart, timeZone)}")
            add("--------------------------------")
            add("Promedio mensual: ${formatNetCurrency("C$", record.averageMonthlyPay)}")
            add("Promedio diario: ${formatNetCurrency("C$", record.averageDailyPay)}")
            if (record.benefitTypeEnum.includesAguinaldo) {
                add("Aguinaldo liquidado: ${formatNetCurrency("C$", record.aguinaldoAmount)}")
            }
            if (record.benefitTypeEnum.includesVacaciones) {
                add("Vacaciones liquidadas: ${formatNetCurrency("C$", record.vacacionesAmount)}")
            }
            add("================================")
            add("TOTAL PAGADO: ${formatNetCurrency("C$", record.totalAmount)}")
            add("================================")
            add("Procesado por: ${record.processedByName} (${record.processedByRole})")
            if (record.notes.isNotBlank()) add("Nota: ${record.notes}")
            add(" ")
            add("Firma Colaborador: _______________")
            add("Firma RRHH/Gerencia: _____________")
        }
    }

    /**
     * Computes full user payroll history and breakdown strictly for the queried payroll date range
     * [startDateKey]..[endDateKey]: worked days, double/holiday days, net salary, loan deductions,
     * non-worked draws & deductions (for Sellers/Rotators), and non-worked days (for Administrators).
     */
    fun computePayrollUserPeriodDetail(
        user: UserEntity,
        startDateKey: String,
        endDateKey: String,
        allUsers: List<UserEntity>,
        allBooths: List<BoothEntity>,
        allDraws: List<DrawEntity>,
        allTickets: List<TicketSaleEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity>,
        internalLoans: List<InternalLoanEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        attendanceLogs: List<AttendanceLogEntity>,
        handovers: List<CashHandoverEntity>,
        collectionInvoices: List<CollectionInvoiceEntity>,
        staffAbsences: List<HrStaffAbsenceEntity> = emptyList(),
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): HrPayrollUserPeriodDetail {
        val startMillis = parseDateKeyToStartMillis(startDateKey, timeZone) ?: 0L
        val endMillis = parseDateKeyToEndMillis(endDateKey, timeZone) ?: serverNowMillis
        val snapshot = computeUserEarningsAndShiftsToDate(
            user = user,
            allBooths = allBooths,
            allDraws = allDraws,
            allTickets = allTickets,
            allUsers = allUsers,
            nonWorkedShifts = nonWorkedShifts,
            substituteShifts = substituteShifts,
            internalLoans = internalLoans,
            holidays = holidays,
            benefitOverrides = benefitOverrides,
            asOfMillis = endMillis,
            rangeStartMillis = startMillis,
            timeZone = timeZone,
            rotatorAssignments = rotatorAssignments
        )

        val hireKey = dayKeyOf(user.effectiveStartDateMillis, timeZone)
        val effectiveStartKey = maxOf(startDateKey.trim(), hireKey)
        val effectiveEndKey = endDateKey.trim()
        val rangeDateKeys = if (effectiveStartKey <= effectiveEndKey) {
            enumerateDateKeysBetween(effectiveStartKey, effectiveEndKey, timeZone, maxDays = 180)
        } else {
            emptyList()
        }

        val userBioLogsInRange = attendanceLogs.filter { log ->
            log.tenantId == user.tenantId &&
                log.userId == user.id &&
                log.checkInTs in startMillis..endMillis
        }
        val bioLogsByDate = userBioLogsInRange.groupBy { dayKeyOf(it.checkInTs, timeZone) }
        val bioDateKeys = bioLogsByDate.keys

        val workedDrawsByDate = snapshot.workedDraws.groupBy { it.dateKey }
        val nonWorkedDrawsByDate = snapshot.nonWorkedDrawsWithSales.groupBy { it.dateKey }

        // Management-recorded absences for Administrators & Cashiers in the queried payroll range
        val userStaffAbsences = if (!user.roleEnum.isStandardSeller) {
            staffAbsences
                .filter { abs ->
                    abs.tenantId == user.tenantId &&
                        abs.userId == user.id &&
                        abs.absenceDateKey >= effectiveStartKey &&
                        abs.absenceDateKey <= effectiveEndKey
                }
                .sortedByDescending { it.absenceDateKey }
        } else {
            emptyList()
        }
        val staffAbsenceByDate = userStaffAbsences.associateBy { it.absenceDateKey }

        // Resolve worked vs non-worked dates according to role:
        // - Sellers & Rotators: worked dates are days with worked draws or attendance check-ins.
        // - Administrators, Cashiers, Management & HR: ASSUMED TO WORK EVERY DAY unless Management
        //   explicitly recorded an absence (HrStaffAbsenceEntity) for that date!
        val workedDateKeysSet: Set<String> = when {
            user.roleEnum.isStandardSeller -> {
                (workedDrawsByDate.keys + bioDateKeys).filter { it in rangeDateKeys }.toSet()
            }
            else -> {
                rangeDateKeys.filter { it !in staffAbsenceByDate.keys }.toSet()
            }
        }

        val staffNonWorkedDateKeys = if (!user.roleEnum.isStandardSeller) {
            rangeDateKeys.filter { it in staffAbsenceByDate.keys }.sortedDescending()
        } else {
            emptyList()
        }

        // Holidays / Double Days in queried payroll period
        val appliedHolidaysByDate = snapshot.appliedHolidays.associateBy { it.dateKey }
        val configuredHolidaysInRange = holidays.filter { h ->
            h.tenantId == user.tenantId && h.dateKey >= startDateKey && h.dateKey <= endDateKey
        }.associateBy { it.dateKey }

        val doubleDayRows: List<HrAppliedHolidayRow> = if (snapshot.appliedHolidays.isNotEmpty()) {
            snapshot.appliedHolidays.filter { it.workedOnHoliday || it.extraPayAmount > 0.0 }
        } else {
            configuredHolidaysInRange.values
                .filter { it.dateKey in workedDateKeysSet && it.payMultiplier >= 2.0 }
                .sortedBy { it.dateKey }
                .map { h ->
                    HrAppliedHolidayRow(
                        holidayId = h.id,
                        dateKey = h.dateKey,
                        name = h.name,
                        multiplier = h.payMultiplier,
                        workedOnHoliday = true,
                        extraPayAmount = 0.0
                    )
                }
        }
        val doubleDaysCount = doubleDayRows.count { it.workedOnHoliday && it.multiplier >= 2.0 }
            .takeIf { it > 0 } ?: doubleDayRows.size

        // Financials matching computePayrollRun 1:1 (evaluating Management-recorded absences)
        val dailyWageEq = resolveDailyWageEquivalent(user)
        val staffAbsenceDeduction = roundMoney(
            userStaffAbsences.sumOf { abs ->
                if (abs.dailySalaryDeduction > 0.0) abs.dailySalaryDeduction else dailyWageEq
            }
        )
        val gross = (snapshot.totalBaseOrCommissionGenerated - staffAbsenceDeduction).coerceAtLeast(0.0)
        val holidayBonus = snapshot.totalHolidayPayGenerated
        val activeLoans = internalLoans.filter { loan ->
            loan.tenantId == user.tenantId &&
                loan.employeeId == user.id &&
                loan.statusEnum == ApprovalStatus.APPROVED &&
                loan.remainingBalance > 0.01
        }
        val loanDed = snapshot.activeLoanInstallment.coerceAtMost(gross + holidayBonus)
        val netPay = (gross + holidayBonus - loanDed).coerceAtLeast(0.0)

        val reserveBase = (gross + holidayBonus).coerceAtLeast(0.0)
        val isReserveEligible = user.roleEnum != UserRole.ROTATOR
        val agRes = if (isReserveEligible) roundMoney(reserveBase * AGUINALDO_RATE) else 0.0
        val vacRes = if (isReserveEligible) roundMoney(reserveBase * VACACIONES_RATE) else 0.0
        val indRes = if (isReserveEligible) roundMoney(reserveBase * INDEMNIZACION_RATE) else 0.0
        val totalRes = roundMoney(agRes + vacRes + indRes)

        val boothLabel = snapshot.assignedBooths.joinToString(", ") { it.name }
            .ifBlank { user.assignedBoothName.ifBlank { user.roleEnum.labelEs } }

        val dailyHistory = rangeDateKeys.sortedDescending().map { dKey ->
            val wDraws = workedDrawsByDate[dKey].orEmpty()
            val nwDraws = nonWorkedDrawsByDate[dKey].orEmpty()
            val holidayRow = appliedHolidaysByDate[dKey]
            val configuredHol = configuredHolidaysInRange[dKey]
            val bioForDay = bioLogsByDate[dKey].orEmpty()
            val staffAbsence = staffAbsenceByDate[dKey]
            val isWorked = dKey in workedDateKeysSet

            val salesForDay = roundMoney(wDraws.sumOf { it.salesAmount })
            val earnedForDay = when {
                user.roleEnum.isStandardSeller -> roundMoney(wDraws.sumOf { it.earnedOrDeductedAmount } + (holidayRow?.extraPayAmount ?: 0.0))
                user.compEnum == CompensationType.FIXED -> roundMoney(
                    (if (isWorked) dailyWageEq else 0.0) + (if (isWorked) (holidayRow?.extraPayAmount ?: 0.0) else 0.0)
                )
                else -> roundMoney(wDraws.sumOf { it.earnedOrDeductedAmount } + (holidayRow?.extraPayAmount ?: 0.0))
            }
            val deductedForDay = if (user.roleEnum.isStandardSeller) {
                roundMoney(nwDraws.sumOf { it.earnedOrDeductedAmount })
            } else if (staffAbsence != null) {
                roundMoney(if (staffAbsence.dailySalaryDeduction > 0.0) staffAbsence.dailySalaryDeduction else dailyWageEq)
            } else {
                0.0
            }

            val isDouble = isWorked && (
                (holidayRow != null && holidayRow.workedOnHoliday && holidayRow.multiplier >= 2.0) ||
                    (configuredHol != null && configuredHol.payMultiplier >= 2.0)
                )

            val dayStatus = when {
                staffAbsence != null -> HrPayrollDayStatus.NON_WORKED
                isDouble -> HrPayrollDayStatus.DOUBLE_DAY
                user.roleEnum.isStandardSeller && nwDraws.isNotEmpty() && wDraws.isNotEmpty() -> HrPayrollDayStatus.PARTIAL_MISSED
                isWorked -> HrPayrollDayStatus.WORKED
                else -> HrPayrollDayStatus.NON_WORKED
            }

            val note = buildList {
                if (staffAbsence != null) {
                    val motive = staffAbsence.reason.ifBlank { "Falta registrada por Gerencia (${staffAbsence.recordedByName})" }
                    add("Falta: $motive")
                } else {
                    if (bioForDay.isNotEmpty()) {
                        add("Asistencia: ${bioForDay.first().punctualityStatus}")
                    }
                    if (holidayRow != null) {
                        add("Feriado: ${holidayRow.name} (${holidayRow.multiplier}x)")
                    } else if (configuredHol != null && isWorked) {
                        add("Feriado: ${configuredHol.name} (${configuredHol.payMultiplier}x)")
                    }
                }
            }.joinToString(" • ")

            HrPayrollUserDailyHistoryRow(
                dateKey = dKey,
                status = dayStatus,
                workedDrawsCount = wDraws.size,
                nonWorkedDrawsCount = nwDraws.size,
                salesAmount = salesForDay,
                earnedAmount = earnedForDay,
                deductedAmount = deductedForDay,
                holidayName = holidayRow?.name ?: configuredHol?.name,
                holidayMultiplier = holidayRow?.multiplier ?: configuredHol?.payMultiplier ?: 1.0,
                holidayExtraPay = holidayRow?.extraPayAmount ?: 0.0,
                hasAttendanceCheckIn = bioForDay.isNotEmpty(),
                attendanceNote = note
            )
        }

        return HrPayrollUserPeriodDetail(
            user = user,
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            boothLabel = boothLabel,
            totalDaysInRange = rangeDateKeys.size,
            workedDaysCount = workedDateKeysSet.size,
            doubleDaysCount = doubleDaysCount,
            doubleDaysRows = doubleDayRows,
            doubleDaysExtraPay = roundMoney(holidayBonus),
            grossBaseOrCommission = roundMoney(gross),
            loanDeduction = roundMoney(loanDed),
            activeLoans = activeLoans,
            netPayable = roundMoney(netPay),
            workedDrawsCount = snapshot.workedDraws.size,
            nonWorkedDrawsCount = snapshot.nonWorkedDrawsWithSales.size,
            nonWorkedDrawsDeductionTotal = snapshot.totalNonWorkedDeductions,
            nonWorkedDraws = snapshot.nonWorkedDrawsWithSales,
            workedDraws = snapshot.workedDraws,
            adminNonWorkedDaysCount = staffNonWorkedDateKeys.size,
            adminNonWorkedDateKeys = staffNonWorkedDateKeys,
            staffAbsencesInPeriod = userStaffAbsences,
            staffAbsenceDeductionTotal = staffAbsenceDeduction,
            aguinaldoReserve = agRes,
            vacacionesReserve = vacRes,
            indemnizacionReserve = indRes,
            totalLiquidationReserve = totalRes,
            dailyHistory = dailyHistory
        )
    }

    /**
     * Generates printable receipt lines for a single user's payroll period detail.
     */
    fun buildPayrollUserDetailReportLines(
        detail: HrPayrollUserPeriodDetail,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> = buildList {
        add("COLABORADOR: ${detail.user.fullName}")
        add("CARGO: ${detail.user.roleEnum.labelEs} • ${detail.user.compensationDisplayLabel}")
        add("PUESTO: ${detail.boothLabel}")
        add("PERIODO: ${formatDisplayDateKey(detail.startDateKey, timeZone)} al ${formatDisplayDateKey(detail.endDateKey, timeZone)}")
        add("--------------------------------")
        add("Días trabajados: ${detail.workedDaysCount} de ${detail.totalDaysInRange}")
        add("Días dobles / feriados: ${detail.doubleDaysCount} (+${formatNetCurrency("C$", detail.doubleDaysExtraPay)})")
        if (detail.user.roleEnum.isStandardSeller) {
            add("Sorteos vendidos: ${detail.workedDrawsCount}")
            add("Sorteos NO vendidos: ${detail.nonWorkedDrawsCount}")
            add("Deducciones sorteos NO vendidos: -${formatNetCurrency("C$", detail.nonWorkedDrawsDeductionTotal)}")
        } else {
            add("Días NO trabajados (faltas): ${detail.adminNonWorkedDaysCount}")
            if (detail.staffAbsenceDeductionTotal > 0.0) {
                add("Deducción por faltas: -${formatNetCurrency("C$", detail.staffAbsenceDeductionTotal)}")
            }
        }
        add("--------------------------------")
        add("Salario / Comisión base: ${formatNetCurrency("C$", detail.grossBaseOrCommission)}")
        if (detail.doubleDaysExtraPay > 0.0) {
            add("Pago días dobles / feriados: +${formatNetCurrency("C$", detail.doubleDaysExtraPay)}")
        }
        add("Deducción de préstamos: -${formatNetCurrency("C$", detail.loanDeduction)}")
        add("================================")
        add("SALARIO NETO A PAGAR: ${formatNetCurrency("C$", detail.netPayable)}")
        add("================================")
        if (detail.totalLiquidationReserve > 0.0) {
            add("Fondo Liquidación: ${formatNetCurrency("C$", detail.totalLiquidationReserve)}")
        }
    }

    fun roundMoney(value: Double): Double = round(value * 100.0) / 100.0
}
