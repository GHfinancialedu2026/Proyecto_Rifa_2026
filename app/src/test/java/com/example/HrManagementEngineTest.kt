package com.example

import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class HrManagementEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun dateStart(dateKey: String): Long =
        HrManagementEngine.parseDateKeyToStartMillis(dateKey, tz)!!

    private fun dateMidday(dateKey: String): Long =
        dateStart(dateKey) + 12L * 3_600_000L

    private fun makeUser(
        id: String,
        role: UserRole = UserRole.SELLER,
        comp: CompensationType = CompensationType.FIXED,
        monthlyFixed: Double = 9000.0,
        dailyWage: Double = 300.0,
        commissionPct: Double = 10.0,
        boothId: String = "b1",
        boothName: String = "Puesto Centro",
        startDateKey: String = "2026-01-01"
    ): UserEntity {
        val startMs = dateStart(startDateKey)
        return UserEntity(
            id = id,
            tenantId = "t1",
            username = id,
            passwordHash = "hash",
            passwordSalt = "salt",
            twoFactorCode = "123456",
            fullName = "Usuario $id",
            role = role.name,
            compensationType = comp.name,
            fixedSalaryPeriod = FixedSalaryPeriod.STANDARD.name,
            monthlyFixedSalary = monthlyFixed,
            dailyWage = dailyWage,
            shift1Wage = 100.0,
            shift2Wage = 100.0,
            shift3Wage = 100.0,
            commissionPct = commissionPct,
            assignedBoothId = boothId,
            assignedBoothName = boothName,
            startDateMillis = startMs,
            createdAt = startMs
        )
    }

    private fun makeBooth(id: String, name: String, sellerId: String) = BoothEntity(
        id = id,
        tenantId = "t1",
        name = name,
        location = "Managua",
        assignedSellerId = sellerId,
        adminId = "admin1",
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "",
        drawSalesLimitsCsv = ""
    )

    private fun makeDraw(id: String, name: String, cutoff: String) = DrawEntity(
        id = id,
        tenantId = "t1",
        name = name,
        colorHex = 0xFF1565C0,
        cutoffTime = cutoff
    )

    private fun makeTicket(
        id: String,
        drawId: String,
        boothId: String,
        sellerId: String,
        amount: Double,
        createdAt: Long
    ) = TicketSaleEntity(
        id = id,
        tenantId = "t1",
        drawId = drawId,
        boothId = boothId,
        boothName = "Puesto Centro",
        sellerId = sellerId,
        customerNameEnc = "Cliente",
        customerPhoneEnc = "8888",
        number = "12",
        amount = amount,
        paymentMethod = "EFECTIVO",
        qrCodeHash = "qr-$id",
        physicalPrinted = true,
        createdAt = createdAt
    )

    @Test
    fun tracksWorkedAndNonWorkedDrawsWithSalesOnAssignedBooth() {
        val seller = makeUser("seller1", comp = CompensationType.FIXED, monthlyFixed = 9000.0, dailyWage = 300.0)
        val rotator = makeUser("rot1", role = UserRole.ROTATOR, comp = CompensationType.FIXED, boothId = "", boothName = "")
        val booth = makeBooth("b1", "Puesto Centro", "seller1")
        val draw1 = makeDraw("d1", "Mañana", "11:00")
        val draw2 = makeDraw("d2", "Tarde", "15:00")

        val tickets = listOf(
            // Seller worked morning draw
            makeTicket("tk1", "d1", "b1", "seller1", 500.0, dateMidday("2026-03-10")),
            // Rotator covered afternoon draw at seller's booth (registered sales while seller didn't work)
            makeTicket("tk2", "d2", "b1", "rot1", 400.0, dateMidday("2026-03-10") + 3_600_000L)
        )

        val snapshot = HrManagementEngine.computeUserEarningsAndShiftsToDate(
            user = seller,
            allBooths = listOf(booth),
            allDraws = listOf(draw1, draw2),
            allTickets = tickets,
            allUsers = listOf(seller, rotator),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = emptyList(),
            benefitOverrides = emptyList(),
            asOfMillis = HrManagementEngine.parseDateKeyToEndMillis("2026-03-10", tz)!!,
            rangeStartMillis = dateStart("2026-03-10"),
            timeZone = tz
        )

        assertEquals(1, snapshot.workedDraws.size)
        assertEquals("d1", snapshot.workedDraws.first().drawId)
        assertEquals(1, snapshot.nonWorkedDrawsWithSales.size)
        assertEquals("d2", snapshot.nonWorkedDrawsWithSales.first().drawId)
        assertEquals(500.0, snapshot.totalSalesRegistered, 0.01)
        assertTrue(snapshot.totalPayGeneratedToDate > 0.0)
    }

    @Test
    fun holidaysApplyToFixedSalaryUsersAndNotCommissionUsers() {
        val fixedSeller = makeUser("fixed1", comp = CompensationType.FIXED, monthlyFixed = 9000.0, dailyWage = 300.0, boothId = "b1")
        val commSeller = makeUser("comm1", comp = CompensationType.PERCENTAGE, commissionPct = 10.0, boothId = "b2")
        val b1 = makeBooth("b1", "Puesto 1", "fixed1")
        val b2 = makeBooth("b2", "Puesto 2", "comm1")
        val draw1 = makeDraw("d1", "Mañana", "11:00")

        val holiday = HrHolidayEntity(
            id = "h1",
            tenantId = "t1",
            year = 2026,
            dateKey = "2026-05-01",
            name = "Día de los Trabajadores",
            payMultiplier = 2.0,
            appliesToFixedSalary = true
        )

        val tickets = listOf(
            makeTicket("tk1", "d1", "b1", "fixed1", 1000.0, dateMidday("2026-05-01")),
            makeTicket("tk2", "d1", "b2", "comm1", 1000.0, dateMidday("2026-05-01"))
        )

        val asOf = HrManagementEngine.parseDateKeyToEndMillis("2026-05-01", tz)!!
        val start = dateStart("2026-05-01")

        val fixedSnap = HrManagementEngine.computeUserEarningsAndShiftsToDate(
            user = fixedSeller,
            allBooths = listOf(b1, b2),
            allDraws = listOf(draw1),
            allTickets = tickets,
            allUsers = listOf(fixedSeller, commSeller),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = listOf(holiday),
            benefitOverrides = emptyList(),
            asOfMillis = asOf,
            rangeStartMillis = start,
            timeZone = tz
        )

        val commSnap = HrManagementEngine.computeUserEarningsAndShiftsToDate(
            user = commSeller,
            allBooths = listOf(b1, b2),
            allDraws = listOf(draw1),
            allTickets = tickets,
            allUsers = listOf(fixedSeller, commSeller),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = listOf(holiday),
            benefitOverrides = emptyList(),
            asOfMillis = asOf,
            rangeStartMillis = start,
            timeZone = tz
        )

        assertEquals(1, fixedSnap.appliedHolidays.size)
        assertEquals(300.0, fixedSnap.totalHolidayPayGenerated, 0.01) // 1 day extra for 2x worked holiday
        assertEquals(0, commSnap.appliedHolidays.size)
        assertEquals(0.0, commSnap.totalHolidayPayGenerated, 0.01)
    }

    @Test
    fun benefitOverridesAndLiquidationRespectEditableTerminationDateAndMotive() {
        val seller = makeUser("seller1", comp = CompensationType.FIXED, monthlyFixed = 9000.0, dailyWage = 300.0, startDateKey = "2025-01-01")
        val booth = makeBooth("b1", "Puesto Centro", "seller1")
        val draw1 = makeDraw("d1", "Mañana", "11:00")
        val override = HrBenefitOverrideEntity(
            id = "ov1",
            tenantId = "t1",
            userId = "seller1",
            year = 2026,
            aguinaldoOverrideAmount = 5200.0,
            vacacionesOverrideAmount = 3100.0
        )

        val termDate = HrManagementEngine.parseDateKeyToEndMillis("2026-06-30", tz)!!

        val dismissalPreview = HrManagementEngine.computeLiquidationPreview(
            user = seller,
            terminationDateMillis = termDate,
            motive = HrLiquidationMotive.DISMISSAL_NO_CAUSE,
            otherDeductions = 200.0,
            allBooths = listOf(booth),
            allDraws = listOf(draw1),
            allTickets = emptyList(),
            allUsers = listOf(seller),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            payrollReceipts = emptyList(),
            holidays = emptyList(),
            benefitOverrides = listOf(override),
            timeZone = tz
        )

        val resignationPreview = HrManagementEngine.computeLiquidationPreview(
            user = seller,
            terminationDateMillis = termDate,
            motive = HrLiquidationMotive.VOLUNTARY_RESIGNATION,
            otherDeductions = 0.0,
            allBooths = listOf(booth),
            allDraws = listOf(draw1),
            allTickets = emptyList(),
            allUsers = listOf(seller),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            payrollReceipts = emptyList(),
            holidays = emptyList(),
            benefitOverrides = listOf(override),
            timeZone = tz
        )

        assertEquals(5200.0, dismissalPreview.aguinaldoAmount, 0.01)
        assertEquals(3100.0, dismissalPreview.vacacionesAmount, 0.01)
        assertTrue(dismissalPreview.indemnizacionAmount > 0.0)
        assertEquals(0.0, resignationPreview.indemnizacionAmount, 0.01)
        assertEquals(200.0, dismissalPreview.otherDeductionsAmount, 0.01)
        assertTrue(dismissalPreview.seniorityDays >= 540)
    }

    @Test
    fun batchPayrollRunComputesExactPayoutAndCajaLiquidacionReserve() {
        val commSeller = makeUser("comm1", comp = CompensationType.PERCENTAGE, commissionPct = 10.0, boothId = "b1")
        val booth = makeBooth("b1", "Puesto Centro", "comm1")
        val draw1 = makeDraw("d1", "Mañana", "11:00")
        val tickets = listOf(
            makeTicket("tk1", "d1", "b1", "comm1", 6000.0, dateMidday("2026-04-05")),
            makeTicket("tk2", "d1", "b1", "comm1", 6000.0, dateMidday("2026-04-06"))
        )

        val run = HrManagementEngine.computePayrollRun(
            frequency = HrPayrollFrequency.WEEKLY,
            startDateKey = "2026-04-01",
            endDateKey = "2026-04-07",
            users = listOf(commSeller),
            allBooths = listOf(booth),
            allDraws = listOf(draw1),
            allTickets = tickets,
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = emptyList(),
            benefitOverrides = emptyList(),
            timeZone = tz
        )

        // 10% commission on 12,000 = 1,200 exact payout
        assertEquals(1200.0, run.totalNetPayable, 0.01)
        // Reserve: 1/12 Aguinaldo (100) + 1/12 Vacaciones (100) + 1/12 Indemnización (100) = 300
        assertEquals(100.0, run.totalAguinaldoReserve, 0.01)
        assertEquals(100.0, run.totalVacacionesReserve, 0.01)
        assertEquals(100.0, run.totalIndemnizacionReserve, 0.01)
        assertEquals(300.0, run.totalLiquidationCajaReserve, 0.01)
    }

    @Test
    fun userAnalyticsComputesAverageSalesAttendanceAndNetProfit() {
        val commSeller = makeUser("comm1", comp = CompensationType.PERCENTAGE, commissionPct = 10.0, boothId = "b1")
        val booth = makeBooth("b1", "Puesto Centro", "comm1")
        val draw1 = makeDraw("d1", "Mañana", "11:00")
        val draw2 = makeDraw("d2", "Tarde", "15:00")

        val tickets = listOf(
            makeTicket("tk1", "d1", "b1", "comm1", 1000.0, dateMidday("2026-04-10")),
            makeTicket("tk2", "d2", "b1", "comm1", 2000.0, dateMidday("2026-04-10") + 3_600_000L)
        )
        val win = WinningNumberSaleEntity(
            id = "w1",
            tenantId = "t1",
            ticketSaleId = "tk1",
            ticketFolioUuid = "f1",
            qrCodeHash = "qr-tk1",
            drawId = "d1",
            drawName = "Mañana",
            drawDateKey = "2026-04-10",
            drawDateMillis = dateMidday("2026-04-10"),
            boothId = "b1",
            boothCode = "P1",
            boothName = "Puesto Centro",
            sellerId = "comm1",
            sellerName = "Usuario comm1",
            sellerRole = UserRole.SELLER.name,
            winningNumber = "12",
            betAmount = 10.0,
            payoutMultiplier = 80.0,
            prizeAmount = 800.0,
            saleCreatedAt = dateMidday("2026-04-10")
        )

        val rows = HrManagementEngine.buildUserAnalytics(
            users = listOf(commSeller),
            allBooths = listOf(booth),
            allDraws = listOf(draw1, draw2),
            allTickets = tickets,
            winningNumberSales = listOf(win),
            attendanceLogs = emptyList(),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = emptyList(),
            benefitOverrides = emptyList(),
            startMillis = dateStart("2026-04-01"),
            endMillis = HrManagementEngine.parseDateKeyToEndMillis("2026-04-15", tz)!!,
            timeZone = tz
        )

        assertEquals(1, rows.size)
        val row = rows.first()
        assertEquals(3000.0, row.totalSales, 0.01)
        assertEquals(1500.0, row.averageSalePerDraw, 0.01)
        assertEquals(3000.0, row.averageSalePerDay, 0.01)
        assertEquals(100.0, row.attendancePct, 0.01)
        assertEquals(300.0, row.userGeneratedPay, 0.01)
        // Net profit = 3000 sales - 800 prizes - 300 user pay = 1900
        assertEquals(1900.0, row.netProfitGenerated, 0.01)
    }

    @Test
    fun monthlyIncomeHistoryTracksMonthlyAccrualsAndRunningBenefits() {
        val commSeller = makeUser("comm1", comp = CompensationType.PERCENTAGE, commissionPct = 10.0, boothId = "b1")
        val booth = makeBooth("b1", "Puesto Centro", "comm1")
        val draw1 = makeDraw("d1", "Mañana", "11:00")
        val tickets = listOf(
            makeTicket("tk1", "d1", "b1", "comm1", 10000.0, dateMidday("2026-01-15")),
            makeTicket("tk2", "d1", "b1", "comm1", 20000.0, dateMidday("2026-02-15"))
        )

        val months = HrManagementEngine.buildMonthlyIncomeBenefitsHistory(
            user = commSeller,
            year = 2026,
            monthFilter = null,
            allBooths = listOf(booth),
            allDraws = listOf(draw1),
            allTickets = tickets,
            allUsers = listOf(commSeller),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            payrollReceipts = emptyList(),
            holidays = emptyList(),
            benefitOverrides = emptyList(),
            serverNowMillis = HrManagementEngine.parseDateKeyToEndMillis("2026-03-01", tz)!!,
            timeZone = tz
        )

        assertEquals(3, months.size) // Mar, Feb, Jan (descending)
        val jan = months.first { it.month == 1 }
        val feb = months.first { it.month == 2 }
        assertEquals(1000.0, jan.netGeneratedPay, 0.01)
        assertEquals(2000.0, feb.netGeneratedPay, 0.01)
        assertTrue(feb.cumulativeBenefitsTotal > jan.cumulativeBenefitsTotal)
        assertFalse(jan.monthLabelEs.isBlank())
    }

    @Test
    fun sellerThreeDrawDailyBaseTracksCoveredDrawAndNobodySoldDrawWithExactDeductions() {
        // Seller dailyWage updated by HR to C$450 -> C$150 per draw across Mañana, Tarde, Noche
        val seller = makeUser(
            id = "seller1",
            comp = CompensationType.FIXED,
            monthlyFixed = 9000.0, // stale monthly should NOT override updated dailyWage
            dailyWage = 450.0,
            boothId = "b1"
        )
        val rotator = makeUser(
            id = "rot1",
            role = UserRole.ROTATOR,
            comp = CompensationType.FIXED,
            dailyWage = 450.0,
            boothId = "",
            boothName = ""
        )
        val booth = makeBooth("b1", "Puesto Centro", "seller1")
        val dManana = makeDraw("d1", "Sorteo Mañana", "11:00")
        val dTarde = makeDraw("d2", "Sorteo Tarde", "15:00")
        val dNoche = makeDraw("d3", "Sorteo Noche", "23:30")

        val tickets = listOf(
            // Seller worked Mañana -> earns 150
            makeTicket("tk1", "d1", "b1", "seller1", 600.0, dateStart("2026-04-12") + 10L * 3_600_000L),
            // Rotator covered Tarde -> seller loses 150, rotator generates 150
            makeTicket("tk2", "d2", "b1", "rot1", 500.0, dateStart("2026-04-12") + 14L * 3_600_000L)
            // Noche: NOBODY sold on 2026-04-12 -> seller loses 150, nobodySold = true, coveringUserEarnedAmount = 0
        )

        val snapshot = HrManagementEngine.computeUserEarningsAndShiftsToDate(
            user = seller,
            allBooths = listOf(booth),
            allDraws = listOf(dManana, dTarde, dNoche),
            allTickets = tickets,
            allUsers = listOf(seller, rotator),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = emptyList(),
            benefitOverrides = emptyList(),
            asOfMillis = HrManagementEngine.parseDateKeyToEndMillis("2026-04-12", tz)!!,
            rangeStartMillis = dateStart("2026-04-12"),
            timeZone = tz
        )

        assertEquals(450.0, snapshot.dailyWageEquivalent, 0.01)
        assertEquals(150.0, snapshot.shift1Equivalent, 0.01)
        assertEquals(150.0, snapshot.shift2Equivalent, 0.01)
        assertEquals(150.0, snapshot.shift3Equivalent, 0.01)

        // 1 worked draw (Mañana) = 150 earned
        assertEquals(1, snapshot.workedDraws.size)
        assertEquals(150.0, snapshot.totalPayGeneratedToDate, 0.01)

        // 2 missed draws: Tarde (covered by rotator) + Noche (nobody sold)
        assertEquals(2, snapshot.nonWorkedDrawsWithSales.size)
        assertEquals(1, snapshot.nonWorkedCoveredCount)
        assertEquals(1, snapshot.nonWorkedNobodySoldCount)
        assertEquals(300.0, snapshot.totalNonWorkedDeductions, 0.01)
        assertEquals(150.0, snapshot.totalCoveredByOthersDeduction, 0.01)
        assertEquals(150.0, snapshot.totalNobodySoldDeduction, 0.01)
        assertEquals(150.0, snapshot.totalCoveringUsersEarnedAmount, 0.01)

        val coveredRow = snapshot.nonWorkedDrawsWithSales.first { !it.nobodySold }
        assertTrue(coveredRow.soldByName.contains("Usuario rot1"))
        assertEquals(150.0, coveredRow.coveringUserEarnedAmount, 0.01)

        val nobodyRow = snapshot.nonWorkedDrawsWithSales.first { it.nobodySold }
        assertTrue(nobodyRow.soldByName.contains("Nadie vendió"))
        assertEquals(150.0, nobodyRow.earnedOrDeductedAmount, 0.01)
        assertEquals(0.0, nobodyRow.coveringUserEarnedAmount, 0.01)
    }

    @Test
    fun rotatorThreeDrawCalculationTracksWorkedCoveredAndNobodySoldAssignedShifts() {
        val seller = makeUser("seller1", comp = CompensationType.FIXED, dailyWage = 300.0, boothId = "b1")
        val rotator = makeUser("rot1", role = UserRole.ROTATOR, comp = CompensationType.FIXED, dailyWage = 360.0, boothId = "", boothName = "")
        val booth = makeBooth("b1", "Puesto Centro", "seller1")
        val dManana = makeDraw("d1", "Sorteo Mañana", "11:00")
        val dTarde = makeDraw("d2", "Sorteo Tarde", "15:00")
        val dNoche = makeDraw("d3", "Sorteo Noche", "23:30")

        // Rotator assigned all 3 draws on 2026-04-14
        val assignment = RotatorBoothAssignmentEntity(
            id = "asg1",
            tenantId = "t1",
            adminId = "admin1",
            adminName = "Admin",
            boothId = "b1",
            boothName = "Puesto Centro",
            previousSellerId = "seller1",
            previousSellerName = "Usuario seller1",
            rotatorId = "rot1",
            rotatorName = "Usuario rot1",
            allDraws = true,
            targetDrawIdsCsv = "",
            targetDrawNames = "Todos",
            startDateKey = "2026-04-14",
            endDateKey = "2026-04-14",
            ratePerDraw = 120.0
        )

        val tickets = listOf(
            // Rotator sold Mañana -> earns 120 (360 / 3)
            makeTicket("tk1", "d1", "b1", "rot1", 400.0, dateStart("2026-04-14") + 10L * 3_600_000L),
            // Seller sold Tarde instead -> rotator missed Tarde (-120), seller earned 100 (300 / 3)
            makeTicket("tk2", "d2", "b1", "seller1", 300.0, dateStart("2026-04-14") + 14L * 3_600_000L)
            // Noche -> nobody sold (-120)
        )

        val snapshot = HrManagementEngine.computeUserEarningsAndShiftsToDate(
            user = rotator,
            allBooths = listOf(booth),
            allDraws = listOf(dManana, dTarde, dNoche),
            allTickets = tickets,
            allUsers = listOf(seller, rotator),
            nonWorkedShifts = emptyList(),
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            holidays = emptyList(),
            benefitOverrides = emptyList(),
            asOfMillis = HrManagementEngine.parseDateKeyToEndMillis("2026-04-14", tz)!!,
            rangeStartMillis = dateStart("2026-04-14"),
            timeZone = tz,
            rotatorAssignments = listOf(assignment)
        )

        assertEquals(1, snapshot.workedDraws.size)
        assertEquals(120.0, snapshot.totalPayGeneratedToDate, 0.01)
        assertEquals(2, snapshot.nonWorkedDrawsWithSales.size)
        assertEquals(1, snapshot.nonWorkedCoveredCount)
        assertEquals(1, snapshot.nonWorkedNobodySoldCount)
        assertEquals(240.0, snapshot.totalNonWorkedDeductions, 0.01)
        assertEquals(100.0, snapshot.totalCoveringUsersEarnedAmount, 0.01)
    }
}
