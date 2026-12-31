package com.example

import com.example.data.local.*
import com.example.data.repository.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class AdminProjectionsEngineTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Managua")
    private val tenantId = "tenant_corp"

    private fun makeAdmin(
        id: String = "admin_1",
        commissionPct: Double = 10.0,
        operationalExpensePct: Double = 5.0,
        comp: CompensationType = CompensationType.PERCENTAGE
    ) = UserEntity(
        id = id,
        tenantId = tenantId,
        username = "admin1",
        fullName = "Carlos Admin",
        role = UserRole.ADMINISTRATOR.name,
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "000000",
        compensationType = comp.name,
        commissionPct = commissionPct,
        operationalExpensePct = operationalExpensePct
    )

    private fun makeSeller(id: String, name: String) = UserEntity(
        id = id,
        tenantId = tenantId,
        username = id,
        fullName = name,
        role = UserRole.SELLER.name,
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "000000"
    )

    private fun makeBooth(
        id: String,
        name: String,
        sellerId: String,
        adminId: String = "admin_1",
        isSuspended: Boolean = false,
        boothTenantId: String = tenantId
    ) = BoothEntity(
        id = id,
        boothCode = "P-$id",
        tenantId = boothTenantId,
        adminId = adminId,
        name = name,
        location = "Centro",
        assignedSellerId = sellerId,
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "draw_1",
        isSuspended = isSuspended
    )

    private fun makeTicket(
        id: String,
        boothId: String,
        sellerId: String,
        amount: Double,
        dayKey: String,
        isVoided: Boolean = false,
        ticketTenantId: String = tenantId
    ): TicketSaleEntity {
        val noonMillis = AdminProjectionsEngine.dayStartMillis(dayKey, tz) + 12L * 3_600_000L
        return TicketSaleEntity(
            id = id,
            tenantId = ticketTenantId,
            drawId = "draw_1",
            boothId = boothId,
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "25",
            amount = amount,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "qr-$id",
            physicalPrinted = true,
            isVoided = isVoided,
            createdAt = noonMillis
        )
    }

    @Test
    fun dateRangePresetsAndInclusiveDayCountsWorkCorrectly() {
        val nowMs = AdminProjectionsEngine.dayStartMillis("2026-03-15", tz) + 14L * 3_600_000L

        assertEquals(
            "2026-03-15" to "2026-03-15",
            AdminProjectionsEngine.resolvePresetRange(ProjectionsDateRangePreset.TODAY, "", "", nowMs, tz)
        )
        assertEquals(
            "2026-03-09" to "2026-03-15",
            AdminProjectionsEngine.resolvePresetRange(ProjectionsDateRangePreset.LAST_7_DAYS, "", "", nowMs, tz)
        )
        assertEquals(
            "2026-03-01" to "2026-03-15",
            AdminProjectionsEngine.resolvePresetRange(ProjectionsDateRangePreset.CURRENT_MONTH, "", "", nowMs, tz)
        )
        // Reversed custom dates are auto-normalized
        assertEquals(
            "2026-03-05" to "2026-03-12",
            AdminProjectionsEngine.resolvePresetRange(
                ProjectionsDateRangePreset.CUSTOM,
                "2026-03-12",
                "2026-03-05",
                nowMs,
                tz
            )
        )
        assertEquals(7, AdminProjectionsEngine.daysBetweenInclusive("2026-03-09", "2026-03-15", tz))
        assertEquals(15, AdminProjectionsEngine.daysBetweenInclusive("2026-03-01", "2026-03-15", tz))
        assertEquals("09/03/2026", AdminProjectionsEngine.formatDisplayDate("2026-03-09"))
    }

    @Test
    fun consolidatedTotalsAndCommissionsRespectAdminScopeAndSearchFilter() {
        val admin = makeAdmin(commissionPct = 10.0, operationalExpensePct = 4.0)
        val s1 = makeSeller("s1", "Ana López")
        val s2 = makeSeller("s2", "Luis Pérez")
        val sOther = makeSeller("s3", "Otro Vendedor")

        val b1 = makeBooth("b1", "Puesto Mercado", "s1", adminId = admin.id)
        val b2 = makeBooth("b2", "Puesto Terminal", "s2", adminId = admin.id)
        val bOtherAdmin = makeBooth("b3", "Puesto Ajeno", "s3", adminId = "admin_2")

        val tickets = listOf(
            makeTicket("t1", "b1", "s1", 6_000.0, "2026-03-10"),
            makeTicket("t2", "b1", "s1", 4_000.0, "2026-03-12"),
            makeTicket("t3", "b2", "s2", 5_000.0, "2026-03-11"),
            // Voided ticket MUST be ignored
            makeTicket("t_void", "b1", "s1", 25_000.0, "2026-03-11", isVoided = true),
            // Outside selected range (2026-03-09..2026-03-15)
            makeTicket("t_old", "b1", "s1", 9_000.0, "2026-03-01"),
            // Belongs to another Admin
            makeTicket("t_other", "b3", "s3", 50_000.0, "2026-03-11")
        )

        val nowMs = AdminProjectionsEngine.dayStartMillis("2026-03-15", tz) + 12L * 3_600_000L
        val report = AdminProjectionsEngine.buildReport(
            admin = admin,
            tenantId = tenantId,
            scopedBooths = listOf(b1, b2, bOtherAdmin),
            users = listOf(admin, s1, s2, sOther),
            tickets = tickets,
            rangeStartDateKey = "2026-03-09",
            rangeEndDateKey = "2026-03-15",
            goalConfig = AdminProjectionGoalConfig(),
            searchQuery = "Mercado",
            serverNowMillis = nowMs,
            timeZone = tz
        )

        // Consolidated totals MUST include all Admin booths (b1=10,000 + b2=5,000 = 15,000) even when text filter is active
        assertEquals(2, report.totalBoothsCount)
        assertEquals(15_000.0, report.totalSalesAllBooths, 0.01)
        assertEquals(1_500.0, report.generatedCommissionPay, 0.01) // 10%
        assertEquals(600.0, report.generatedOperationalCommission, 0.01) // 4%
        assertEquals(2_100.0, report.totalCombinedAdminCommission, 0.01)
        assertFalse(report.hasActiveGoal)

        // Filtered booth list shows only "Puesto Mercado"
        assertEquals(1, report.boothRows.size)
        assertEquals("Puesto Mercado", report.boothRows.first().boothName)
        assertEquals(10_000.0, report.boothRows.first().totalSales, 0.01)
    }

    @Test
    fun paymentGoalCalculatesExactDailyPerSellerTargetAndBoothComparisons() {
        val admin = makeAdmin(commissionPct = 10.0, operationalExpensePct = 5.0)
        val sellers = (1..5).map { makeSeller("s$it", "Vendedor $it") }
        val booths = (1..5).map { makeBooth("b$it", "Puesto $it", "s$it", adminId = admin.id) }

        // 7-day analysis window: 2026-03-09 .. 2026-03-15 (7 days)
        // Goal window: 2026-03-01 .. 2026-03-15 (15 days)
        // Target payment: C$ 15,000 at 10% commission -> required total sales = C$ 150,000
        // Required daily across 5 active booths = 150,000 / 15 = C$ 10,000/day
        // Required daily PER SELLER = 10,000 / 5 = C$ 2,000/day (Weekly = C$ 14,000/week)
        val tickets = listOf(
            // Booth 1 sells 21,000 over 7 days -> 3,000/day (MEETS_GOAL, +1,000/day, 150%)
            makeTicket("t1", "b1", "s1", 21_000.0, "2026-03-10"),
            // Booth 2 sells 11,900 over 7 days -> 1,700/day (NEAR_GOAL, -300/day, 85%)
            makeTicket("t2", "b2", "s2", 11_900.0, "2026-03-11"),
            // Booth 3 sells 7,000 over 7 days -> 1,000/day (BELOW_GOAL, -1,000/day, 50%)
            makeTicket("t3", "b3", "s3", 7_000.0, "2026-03-12"),
            // Booth 4 sells 14,000 over 7 days -> 2,000/day (MEETS_GOAL, 0/day, 100%)
            makeTicket("t4", "b4", "s4", 14_000.0, "2026-03-13"),
            // Booth 5 sells 0 -> 0/day (BELOW_GOAL, -2,000/day, 0%)
            // Additional earlier sale inside goal window (2026-03-02) to verify goal window progress
            makeTicket("t_early", "b1", "s1", 21_100.0, "2026-03-02")
        )

        // Current day = 2026-03-11 -> 5 remaining days in goal window (11,12,13,14,15)
        val nowMs = AdminProjectionsEngine.dayStartMillis("2026-03-11", tz) + 10L * 3_600_000L
        val goal = AdminProjectionGoalConfig(
            targetPaymentAmount = 15_000.0,
            goalStartDateKey = "2026-03-01",
            goalEndDateKey = "2026-03-15",
            goalBasis = ProjectionGoalBasis.COMMISSION_PAY_ONLY
        )

        val report = AdminProjectionsEngine.buildReport(
            admin = admin,
            tenantId = tenantId,
            scopedBooths = booths,
            users = listOf(admin) + sellers,
            tickets = tickets,
            rangeStartDateKey = "2026-03-09",
            rangeEndDateKey = "2026-03-15",
            goalConfig = goal,
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertTrue(report.hasActiveGoal)
        assertEquals(15, report.goalDaysCount)
        assertEquals(10.0, report.effectiveGoalRatePct, 0.001)
        assertEquals(150_000.0, report.requiredTotalSalesForGoal, 0.01)
        assertEquals(10_000.0, report.requiredDailySalesAllBooths, 0.01)
        assertEquals(2_000.0, report.requiredDailySalesPerSeller, 0.01)
        assertEquals(14_000.0, report.requiredWeeklySalesPerSeller, 0.01)

        // Goal window actuals: 21,000 + 11,900 + 7,000 + 14,000 + 21,100 = 75,000 (50% of 150,000)
        assertEquals(75_000.0, report.actualSalesInGoalWindow, 0.01)
        assertEquals(7_500.0, report.actualEarnedInGoalWindow, 0.01)
        assertEquals(75_000.0, report.remainingSalesForGoal, 0.01)
        assertEquals(50.0, report.goalProgressPct, 0.01)
        assertEquals(5, report.remainingDaysInGoal)
        // Adjusted daily per seller over remaining 5 days = (75,000 / 5) / 5 = 3,000/day
        assertEquals(3_000.0, report.adjustedDailyPerSellerRemaining, 0.01)

        val rowByBooth = report.boothRows.associateBy { it.boothId }
        val r1 = rowByBooth.getValue("b1")
        assertEquals(3_000.0, r1.dailyAverageSales, 0.01)
        assertEquals(21_000.0, r1.weeklyAverageSales, 0.01)
        assertEquals(1_000.0, r1.dailyGapAmount, 0.01)
        assertEquals(BoothGoalStatus.MEETS_GOAL, r1.goalStatus)

        val r2 = rowByBooth.getValue("b2")
        assertEquals(1_700.0, r2.dailyAverageSales, 0.01)
        assertEquals(11_900.0, r2.weeklyAverageSales, 0.01)
        assertEquals(-300.0, r2.dailyGapAmount, 0.01)
        assertEquals(85.0, r2.dailyCompliancePct, 0.01)
        assertEquals(BoothGoalStatus.NEAR_GOAL, r2.goalStatus)

        val r3 = rowByBooth.getValue("b3")
        assertEquals(1_000.0, r3.dailyAverageSales, 0.01)
        assertEquals(7_000.0, r3.weeklyAverageSales, 0.01)
        assertEquals(-1_000.0, r3.dailyGapAmount, 0.01)
        assertEquals(BoothGoalStatus.BELOW_GOAL, r3.goalStatus)

        assertEquals(2, report.boothsMeetingGoalCount) // b1 and b4
        assertEquals(3, report.boothsBelowGoalCount) // b2, b3, b5

        // Verify printable lines contain key sections
        val lines = AdminProjectionsEngine.buildPrintableProjectionLines(report, nowMs, tz)
        assertTrue(lines.any { it.contains("REPORTE DE PROYECCIONES") })
        assertTrue(lines.any { it.contains("Pago Comisión") })
        assertTrue(lines.any { it.contains("Comis. Operativa") })
        assertTrue(lines.any { it.contains("Meta Diaria / Puesto") })
        assertTrue(lines.any { it.contains("Puesto 1") })
    }

    @Test
    fun combinedCommissionAndOperationalGoalBasisUsesCombinedRate() {
        val admin = makeAdmin(commissionPct = 10.0, operationalExpensePct = 5.0)
        val booths = (1..5).map { makeBooth("b$it", "Puesto $it", "s$it", adminId = admin.id) }
        val nowMs = AdminProjectionsEngine.dayStartMillis("2026-03-10", tz)

        val report = AdminProjectionsEngine.buildReport(
            admin = admin,
            tenantId = tenantId,
            scopedBooths = booths,
            users = listOf(admin),
            tickets = emptyList(),
            rangeStartDateKey = "2026-03-01",
            rangeEndDateKey = "2026-03-15",
            goalConfig = AdminProjectionGoalConfig(
                targetPaymentAmount = 15_000.0,
                goalStartDateKey = "2026-03-01",
                goalEndDateKey = "2026-03-15",
                goalBasis = ProjectionGoalBasis.COMBINED_WITH_OPERATIONAL
            ),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertEquals(15.0, report.effectiveGoalRatePct, 0.001)
        assertEquals(100_000.0, report.requiredTotalSalesForGoal, 0.01)
        assertEquals(6_666.67, report.requiredDailySalesAllBooths, 0.01)
        assertEquals(1_333.33, report.requiredDailySalesPerSeller, 0.01)
    }
}
