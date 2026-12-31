package com.example

import com.example.data.local.*
import com.example.data.repository.SellerFinanzasCollectionScope
import com.example.data.repository.SellerFinanzasDrawRow
import com.example.data.repository.SellerFinanzasEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SellerFinanzasEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun epochAt(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance(tz).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleUser(
        id: String,
        name: String,
        role: UserRole,
        comp: CompensationType,
        commissionPct: Double = 10.0
    ) = UserEntity(
        id = id,
        tenantId = "t1",
        username = id,
        fullName = name,
        role = role.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "123456",
        compensationType = comp.name,
        commissionPct = commissionPct
    )

    @Test
    fun finanzasMenuIsAvailableToCommissionAndFixedSellersOnly() {
        val commissionSeller = sampleUser("s1", "Ana", UserRole.SELLER, CompensationType.PERCENTAGE, 12.0)
        val fixedSeller = sampleUser("s2", "Carlos", UserRole.SELLER, CompensationType.FIXED, 0.0)
        val commissionRotator = sampleUser("r1", "Luis", UserRole.ROTATOR, CompensationType.PERCENTAGE, 12.0)
        val fixedRotator = sampleUser("r2", "Sofía", UserRole.ROTATOR, CompensationType.FIXED, 0.0)
        val admin = sampleUser("a1", "Admin", UserRole.ADMINISTRATOR, CompensationType.PERCENTAGE, 5.0)

        assertTrue(SellerFinanzasEngine.isFinanzasAvailableForUser(commissionSeller))
        assertTrue(SellerFinanzasEngine.isFinanzasAvailableForUser(fixedSeller))
        assertFalse(SellerFinanzasEngine.isFinanzasAvailableForUser(commissionRotator))
        assertFalse(SellerFinanzasEngine.isFinanzasAvailableForUser(fixedRotator))
        assertFalse(SellerFinanzasEngine.isFinanzasAvailableForUser(admin))
        assertFalse(SellerFinanzasEngine.isFinanzasAvailableForUser(null))
    }

    @Test
    fun buildsOnlyLoggedInSellerDrawsExcludingRotatorsOtherSellersDraftsVoidedAndDuplicates() {
        val nowMillis = epochAt(2026, Calendar.NOVEMBER, 30, 14, 0)
        val day1Ts = epochAt(2026, Calendar.NOVEMBER, 29, 10, 15)
        val day2Ts = epochAt(2026, Calendar.NOVEMBER, 30, 13, 30)

        val seller = sampleUser("seller1", "Ana Vendedora", UserRole.SELLER, CompensationType.PERCENTAGE, 12.5)

        val draw11 = DrawEntity(
            id = "d_11am",
            tenantId = "t1",
            name = "11 AM",
            colorHex = 0xFF0F766EL,
            cutoffTime = "11:00",
            payoutMultiplier = 70.0
        )
        val draw3 = DrawEntity(
            id = "d_3pm",
            tenantId = "t1",
            name = "3 PM",
            colorHex = 0xFF1D4ED8L,
            cutoffTime = "15:00",
            payoutMultiplier = 70.0
        )

        val persisted = listOf(
            // Nov 29 - 11 AM: Seller1 sold 600 -> INCLUDED
            FinishedDrawRecordEntity(
                id = "d_11am_b1_seller1_2026-11-29",
                tenantId = "t1",
                drawId = "d_11am",
                drawName = "11 AM",
                drawColorHex = draw11.colorHex,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "b1",
                boothName = "Puesto Central",
                adminId = "admin1",
                adminName = "Admin 1",
                sellerId = "seller1",
                sellerName = "Ana Vendedora",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = day1Ts,
                totalSold = 600.0,
                playCount = 12,
                winningNumber = "07",
                equivalentPrize = 140.0,
                winningPlayCount = 1,
                collectionStatus = "COLLECTED"
            ),
            // Nov 29 - 11 AM in SAME booth sold by Rotator -> MUST BE EXCLUDED!
            FinishedDrawRecordEntity(
                id = "d_11am_b1_rot1_2026-11-29",
                tenantId = "t1",
                drawId = "d_11am",
                drawName = "11 AM",
                drawColorHex = draw11.colorHex,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "b1",
                boothName = "Puesto Central",
                adminId = "admin1",
                adminName = "Admin 1",
                sellerId = "rot1",
                sellerName = "Luis Rotador",
                sellerRole = UserRole.ROTATOR.name,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = day1Ts + 5_000L,
                totalSold = 400.0,
                playCount = 8,
                winningNumber = "07",
                equivalentPrize = 350.0,
                winningPlayCount = 1,
                collectionStatus = "COLLECTED"
            ),
            // Nov 29 - 3 PM in SAME booth sold ONLY by Rotator -> MUST BE EXCLUDED!
            FinishedDrawRecordEntity(
                id = "d_3pm_b1_rot1_2026-11-29",
                tenantId = "t1",
                drawId = "d_3pm",
                drawName = "3 PM",
                drawColorHex = draw3.colorHex,
                cutoffTime = "15:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "b1",
                boothName = "Puesto Central",
                adminId = "admin1",
                adminName = "Admin 1",
                sellerId = "rot1",
                sellerName = "Luis Rotador",
                sellerRole = UserRole.ROTATOR.name,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = day1Ts + 14_400_000L,
                totalSold = 750.0,
                playCount = 15,
                winningNumber = "15",
                equivalentPrize = 0.0,
                winningPlayCount = 0,
                collectionStatus = "COLLECTED"
            ),
            // Another Seller -> MUST BE EXCLUDED!
            FinishedDrawRecordEntity(
                id = "d_11am_b2_seller2_2026-11-29",
                tenantId = "t1",
                drawId = "d_11am",
                drawName = "11 AM",
                drawColorHex = draw11.colorHex,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "b2",
                boothName = "Otro Puesto",
                adminId = "admin1",
                adminName = "Admin 1",
                sellerId = "seller2",
                sellerName = "Carlos Vendedor",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = day1Ts,
                totalSold = 5000.0,
                playCount = 40,
                winningNumber = "07",
                equivalentPrize = 0.0,
                winningPlayCount = 0,
                collectionStatus = "PENDING"
            )
        )

        val tickets = listOf(
            // Duplicate of already-persisted Nov 29 seller1 shift -> MUST NOT DOUBLE COUNT
            TicketSaleEntity(
                id = "tk-dup",
                ticketFolioUuid = "f-dup",
                tenantId = "t1",
                drawId = "d_11am",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "seller1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "12",
                amount = 600.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "Q1",
                physicalPrinted = true,
                createdAt = day1Ts
            ),
            // Live Nov 30 3 PM shift sold by seller1 (250) -> INCLUDED
            TicketSaleEntity(
                id = "tk-live-sel",
                ticketFolioUuid = "f-live-1",
                tenantId = "t1",
                drawId = "d_3pm",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "seller1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "21",
                amount = 250.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "Q2",
                physicalPrinted = true,
                createdAt = day2Ts
            ),
            // Live Nov 30 3 PM shift sold by Rotator in SAME booth -> MUST BE EXCLUDED!
            TicketSaleEntity(
                id = "tk-live-rot",
                ticketFolioUuid = "f-live-2",
                tenantId = "t1",
                drawId = "d_3pm",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "rot1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "33",
                amount = 150.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "Q3",
                physicalPrinted = true,
                createdAt = day2Ts + 2_000L
            ),
            // Voided ticket by seller1 -> MUST BE EXCLUDED
            TicketSaleEntity(
                id = "tk-void",
                ticketFolioUuid = "f-void",
                tenantId = "t1",
                drawId = "d_3pm",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "seller1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "55",
                amount = 900.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "Q4",
                physicalPrinted = true,
                isVoided = true,
                createdAt = day2Ts + 3_000L
            ),
            // Unfinalized POS draft ticket by seller1 -> MUST BE EXCLUDED
            TicketSaleEntity(
                id = "tk-draft",
                ticketFolioUuid = "f-draft",
                tenantId = "t1",
                drawId = "d_3pm",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "seller1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "77",
                amount = 800.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "${TicketSaleEntity.POS_DRAFT_QR_PREFIX}Q5",
                physicalPrinted = false,
                createdAt = day2Ts + 4_000L
            )
        )

        val rows = SellerFinanzasEngine.buildSellerSalesRows(
            seller = seller,
            tenantId = "t1",
            persistedFinishedRecords = persisted,
            draws = listOf(draw11, draw3),
            tickets = tickets,
            dailyRegistry = emptyList(),
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        // Only 2 draws sold by seller1: Nov 30 (3 PM, 250.0) and Nov 29 (11 AM, 600.0)
        assertEquals(2, rows.size)

        val nov30Row = rows[0]
        assertEquals("d_3pm", nov30Row.drawId)
        assertEquals("2026-11-30", nov30Row.shiftDayKey)
        assertEquals(250.0, nov30Row.totalSales, 0.001) // Rotator's 150 excluded!
        assertEquals(0.0, nov30Row.rowPrize, 0.001)
        assertEquals(1, nov30Row.playCount)
        assertTrue(nov30Row.isActiveShift)

        val nov29Row = rows[1]
        assertEquals("d_11am", nov29Row.drawId)
        assertEquals("2026-11-29", nov29Row.shiftDayKey)
        assertEquals(600.0, nov29Row.totalSales, 0.001) // Rotator's 400 excluded, tk-dup not doubled!
        assertEquals("07", nov29Row.winningNumber)
        assertEquals(140.0, nov29Row.rowPrize, 0.001) // Only seller1's prize, not rotator's 350!
        assertEquals(12, nov29Row.playCount)
        assertFalse(nov29Row.isActiveShift)

        // Commission computed ONLY on seller1's draws: (250 + 600) * 12.5% = 106.25
        val summary = SellerFinanzasEngine.computeCommissionSummary(
            seller = seller,
            filteredRows = rows,
            startDateMillis = null,
            endDateMillis = null,
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            payrollReceipts = emptyList(),
            timeZone = tz
        )
        assertEquals(2, summary.totalDraws)
        assertEquals(850.0, summary.totalSales, 0.001)
        assertEquals(106.25, summary.grossCommissionEarned, 0.001)

        // Filter by date interval (Nov 30 only)
        val onlyNov30 = SellerFinanzasEngine.filterSellerSalesRows(
            rows = rows,
            startDateMillis = day2Ts,
            endDateMillis = day2Ts,
            drawIdFilter = "",
            timeZone = tz
        )
        assertEquals(1, onlyNov30.size)
        assertEquals("d_3pm", onlyNov30.first().drawId)

        // Filter by specific shift/draw (11 AM only)
        val only11Am = SellerFinanzasEngine.filterSellerSalesRows(
            rows = rows,
            startDateMillis = null,
            endDateMillis = null,
            drawIdFilter = "d_11am",
            timeZone = tz
        )
        assertEquals(1, only11Am.size)
        assertEquals(600.0, only11Am.first().totalSales, 0.001)
        assertTrue(only11Am.first().isCollected)

        // Filter by Sorteos Cobrados vs Todos
        val onlyCollected = SellerFinanzasEngine.filterSellerSalesRows(
            rows = rows,
            startDateMillis = null,
            endDateMillis = null,
            drawIdFilter = "",
            collectionScope = SellerFinanzasCollectionScope.COLLECTED_ONLY,
            timeZone = tz
        )
        assertEquals(1, onlyCollected.size)
        assertEquals("d_11am", onlyCollected.first().drawId)
        assertTrue(onlyCollected.first().isCollected)

        val collectedSummary = SellerFinanzasEngine.computeCommissionSummary(
            seller = seller,
            filteredRows = onlyCollected,
            startDateMillis = null,
            endDateMillis = null,
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            payrollReceipts = emptyList(),
            timeZone = tz
        )
        // Only collected Nov 29 draw (600 * 12.5% = 75.0)
        assertEquals(1, collectedSummary.totalDraws)
        assertEquals(600.0, collectedSummary.totalSales, 0.001)
        assertEquals(75.0, collectedSummary.grossCommissionEarned, 0.001)

        val allScope = SellerFinanzasEngine.filterSellerSalesRows(
            rows = rows,
            startDateMillis = null,
            endDateMillis = null,
            drawIdFilter = "",
            collectionScope = SellerFinanzasCollectionScope.ALL,
            timeZone = tz
        )
        assertEquals(2, allScope.size)
    }

    @Test
    fun computesCommissionSummaryWithDeductionsLoansStatutoryAccrualsAndLatestReceipt() {
        val day1Ts = epochAt(2026, Calendar.NOVEMBER, 29, 11, 0)
        val day2Ts = epochAt(2026, Calendar.NOVEMBER, 30, 15, 0)
        val seller = sampleUser("seller1", "Ana Vendedora", UserRole.SELLER, CompensationType.PERCENTAGE, 15.0)

        val filteredRows = listOf(
            SellerFinanzasDrawRow(
                rowKey = "d_11am_2026-11-29",
                drawId = "d_11am",
                drawName = "11 AM",
                drawColorHex = 0xFF0F766EL,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = day1Ts,
                displayDate = "29/11/2026",
                shortDisplayDate = "29/11/26",
                totalSales = 1200.0,
                winningNumber = "07",
                rowPrize = 7000.0, // Large prize on row MUST NOT reduce or affect commission!
                playCount = 15
            ),
            SellerFinanzasDrawRow(
                rowKey = "d_3pm_2026-11-30",
                drawId = "d_3pm",
                drawName = "3 PM",
                drawColorHex = 0xFF1D4ED8L,
                cutoffTime = "15:00",
                payoutMultiplier = 70.0,
                shiftDayKey = "2026-11-30",
                shiftDateMillis = day2Ts,
                displayDate = "30/11/2026",
                shortDisplayDate = "30/11/26",
                totalSales = 800.0,
                winningNumber = "42",
                rowPrize = 1400.0,
                playCount = 10
            )
        )

        val substituteShifts = listOf(
            SubstituteShiftEntity(
                id = "sub-1",
                tenantId = "t1",
                rotatorId = "rot1",
                rotatorName = "Luis Rotador",
                absentSellerId = "seller1",
                absentSellerName = "Ana Vendedora",
                boothId = "b1",
                boothName = "Puesto Central",
                shiftName = "3 PM",
                shiftWageAmount = 50.0,
                durationMinutes = 180,
                createdAt = day2Ts
            ),
            SubstituteShiftEntity(
                id = "sub-2",
                tenantId = "t1",
                rotatorId = "rot1",
                rotatorName = "Luis Rotador",
                absentSellerId = "otherSeller",
                absentSellerName = "Otro",
                boothId = "b2",
                boothName = "Puesto 2",
                shiftName = "3 PM",
                shiftWageAmount = 90.0,
                durationMinutes = 180,
                createdAt = day2Ts
            )
        )

        val loans = listOf(
            InternalLoanEntity(
                id = "loan-1",
                tenantId = "t1",
                administratorId = "admin1",
                employeeId = "seller1",
                employeeName = "Ana Vendedora",
                principalAmount = 400.0,
                interestRatePct = 5.0,
                totalInstallments = 10,
                remainingBalance = 200.0,
                installmentCapital = 40.0,
                installmentInterest = 5.0,
                status = ApprovalStatus.APPROVED.name,
                createdAt = day1Ts
            ),
            InternalLoanEntity(
                id = "loan-2",
                tenantId = "t1",
                administratorId = "admin1",
                employeeId = "seller1",
                employeeName = "Ana Vendedora",
                principalAmount = 500.0,
                interestRatePct = 5.0,
                totalInstallments = 10,
                remainingBalance = 500.0,
                installmentCapital = 50.0,
                installmentInterest = 10.0,
                status = ApprovalStatus.LOCKED_PENDING.name,
                createdAt = day1Ts
            )
        )

        val receipts = listOf(
            PayrollReceiptEntity(
                id = "pr-old",
                tenantId = "t1",
                employeeId = "seller1",
                employeeName = "Ana Vendedora",
                employeeRole = UserRole.SELLER.name,
                paidByRole = UserRole.ADMINISTRATOR.name,
                periodLabel = "Quincena 1 Nov",
                drawScopeKey = "ALL",
                daysWorked = 15,
                baseSalary = 0.0,
                commissions = 250.0,
                shiftDeductions = 0.0,
                substituteCredits = 0.0,
                holidayAndBonus = 0.0,
                vacationAccrual = 10.4,
                aguinaldoAccrual = 20.82,
                severanceAccrual = 13.32,
                loanCapitalDeduction = 0.0,
                loanInterestDeduction = 0.0,
                netPayable = 250.0,
                status = PayrollStatus.LIQUIDADO.name,
                createdAt = day1Ts - 86_400_000L * 10
            ),
            PayrollReceiptEntity(
                id = "pr-latest",
                tenantId = "t1",
                employeeId = "seller1",
                employeeName = "Ana Vendedora",
                employeeRole = UserRole.SELLER.name,
                paidByRole = UserRole.ADMINISTRATOR.name,
                periodLabel = "Quincena 2 Nov",
                drawScopeKey = "ALL",
                daysWorked = 15,
                baseSalary = 0.0,
                commissions = 300.0,
                shiftDeductions = 50.0,
                substituteCredits = 0.0,
                holidayAndBonus = 0.0,
                vacationAccrual = 10.4,
                aguinaldoAccrual = 20.825,
                severanceAccrual = 13.325,
                loanCapitalDeduction = 40.0,
                loanInterestDeduction = 5.0,
                netPayable = 205.0,
                status = PayrollStatus.APPROVED.name,
                createdAt = day2Ts
            )
        )

        val summary = SellerFinanzasEngine.computeCommissionSummary(
            seller = seller,
            filteredRows = filteredRows,
            startDateMillis = day1Ts,
            endDateMillis = day2Ts,
            substituteShifts = substituteShifts,
            internalLoans = loans,
            payrollReceipts = receipts,
            timeZone = tz
        )

        assertEquals(2, summary.totalDraws)
        assertEquals(25, summary.totalPlays)
        assertEquals(2000.0, summary.totalSales, 0.001)
        assertEquals(1000.0, summary.averageSalePerDraw, 0.001)
        assertEquals(15.0, summary.commissionPct, 0.001)
        // Gross commission = 2000 * 15% = 300.0 (prizes ignored)
        assertEquals(300.0, summary.grossCommissionEarned, 0.001)
        assertEquals(150.0, summary.averageCommissionPerDraw, 0.001)
        assertEquals(50.0, summary.rotatorShiftDeductions, 0.001)
        assertEquals(1, summary.rotatorShiftDeductionsCount)
        assertEquals(45.0, summary.activeLoanInstallmentDeduction, 0.001)
        assertEquals(200.0, summary.activeLoanRemainingBalance, 0.001)
        assertEquals(1, summary.activeLoanCount)
        // Gross after shift deductions = 300 - 50 = 250; Estimated net = 250 - 45 = 205.0
        assertEquals(205.0, summary.estimatedNetCommissionPayable, 0.001)
        assertNotNull(summary.latestPayrollReceipt)
        assertEquals("pr-latest", summary.latestPayrollReceipt?.id)
    }

    @Test
    fun fixedSalarySellerComputesShiftEquivalentsRotatorDiscountAndLoanDeduction() {
        val nowMillis = epochAt(2026, Calendar.NOVEMBER, 30, 22, 0)
        val day1Morning = epochAt(2026, Calendar.NOVEMBER, 29, 10, 30)
        val day1Afternoon = epochAt(2026, Calendar.NOVEMBER, 29, 14, 30)
        val day1Night = epochAt(2026, Calendar.NOVEMBER, 29, 20, 15)
        val day2Morning = epochAt(2026, Calendar.NOVEMBER, 30, 10, 20)
        val day2Afternoon = epochAt(2026, Calendar.NOVEMBER, 30, 14, 40)

        val fixedSeller = UserEntity(
            id = "seller_fixed",
            tenantId = "t1",
            username = "carlos_fijo",
            fullName = "Carlos Fijo",
            role = UserRole.SELLER.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            compensationType = CompensationType.FIXED.name,
            commissionPct = 0.0,
            dailyWage = 370.0,
            shift1Wage = 100.0,
            shift2Wage = 120.0,
            shift3Wage = 150.0
        )
        val rotator = sampleUser("rot1", "Luis Rotador", UserRole.ROTATOR, CompensationType.FIXED, 0.0)

        val draw11 = DrawEntity(
            id = "d_11am",
            tenantId = "t1",
            name = "11 AM",
            colorHex = 0xFF0F766EL,
            cutoffTime = "11:00",
            payoutMultiplier = 70.0
        )
        val draw3 = DrawEntity(
            id = "d_3pm",
            tenantId = "t1",
            name = "3 PM",
            colorHex = 0xFF1D4ED8L,
            cutoffTime = "15:00",
            payoutMultiplier = 70.0
        )
        val draw9 = DrawEntity(
            id = "d_9pm",
            tenantId = "t1",
            name = "9 PM",
            colorHex = 0xFF7C3AEDL,
            cutoffTime = "21:00",
            payoutMultiplier = 70.0
        )
        val draws = listOf(draw9, draw11, draw3) // intentionally unsorted to test cutoff ordering
        val booth = BoothEntity(
            id = "b1",
            tenantId = "t1",
            name = "Puesto Norte",
            location = "Norte",
            salesLimit = 10000.0,
            baselineSalesLimit = 10000.0,
            adminId = "admin1",
            assignedSellerId = "seller_fixed",
            permittedDrawIdsCsv = "d_11am,d_3pm,d_9pm"
        )

        fun makeTicket(
            folio: String,
            sellerId: String,
            drawId: String,
            number: String,
            amount: Double,
            createdAt: Long
        ) = TicketSaleEntity(
            tenantId = "t1",
            ticketFolioUuid = folio,
            boothId = "b1",
            sellerId = sellerId,
            drawId = drawId,
            number = number,
            amount = amount,
            customerNameEnc = "",
            customerPhoneEnc = "",
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "qr_$folio",
            physicalPrinted = true,
            createdAt = createdAt
        )

        val tickets = listOf(
            // Seller sold 3 shifts: Nov 29 11AM (100), Nov 29 9PM (150), Nov 30 11AM (100) => Total 350
            makeTicket("f1", "seller_fixed", "d_11am", "12", 500.0, day1Morning),
            makeTicket("f2", "seller_fixed", "d_9pm", "34", 400.0, day1Night),
            makeTicket("f3", "seller_fixed", "d_11am", "56", 600.0, day2Morning),
            // Rotator sold 2 shifts: Nov 29 3PM (120) and Nov 30 3PM (120) => Total discount 240
            makeTicket("r1", "rot1", "d_3pm", "77", 300.0, day1Afternoon),
            makeTicket("r2", "rot1", "d_3pm", "88", 350.0, day2Afternoon)
        )

        // Matching persisted non-worked shift for Nov 29 3PM — must NOT double count with ticket r1
        val nonWorkedShifts = listOf(
            SellerNonWorkedShiftEntity(
                id = "nw1",
                tenantId = "t1",
                assignmentId = "asg1",
                adminId = "admin1",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Norte",
                sellerId = "seller_fixed",
                sellerName = "Carlos Fijo",
                rotatorId = "rot1",
                rotatorName = "Luis Rotador",
                drawId = "d_3pm",
                drawName = "3 PM",
                cutoffTime = "15:00",
                shiftDateKey = "2026-11-29",
                shiftDateMillis = day1Afternoon,
                sellerShiftWageDeduction = 120.0,
                rotatorRatePerDraw = 120.0,
                rotatorSalesTotal = 300.0,
                rotatorTicketCount = 1,
                rotatorSoldInDraw = true,
                rotatorEarnedAmount = 120.0
            )
        )

        val loans = listOf(
            InternalLoanEntity(
                id = "loan_active",
                tenantId = "t1",
                administratorId = "admin1",
                employeeId = "seller_fixed",
                employeeName = "Carlos Fijo",
                principalAmount = 500.0,
                interestRatePct = 0.0,
                totalInstallments = 5,
                remainingBalance = 300.0,
                installmentCapital = 80.0,
                installmentInterest = 10.0,
                status = ApprovalStatus.APPROVED.name,
                createdAt = day1Morning
            )
        )

        val orderedDraws = SellerFinanzasEngine.resolveOrderedBoothDraws(booth, draws)
        val rows = SellerFinanzasEngine.buildSellerSalesRows(
            seller = fixedSeller,
            tenantId = "t1",
            persistedFinishedRecords = emptyList(),
            draws = draws,
            tickets = tickets,
            dailyRegistry = emptyList(),
            serverNowMillis = nowMillis,
            timeZone = tz,
            booth = booth
        )

        assertEquals(3, rows.size)
        val totalShiftEqFromRows = rows.sumOf { it.fixedShiftEquivalent }
        assertEquals(350.0, totalShiftEqFromRows, 0.001)

        val rotatorSummary = SellerFinanzasEngine.buildBoothRotatorExcludedSummary(
            seller = fixedSeller,
            booth = booth,
            tickets = tickets,
            draws = draws,
            users = listOf(fixedSeller, rotator),
            assignments = emptyList(),
            startDateMillis = null,
            endDateMillis = null,
            drawIdFilter = "",
            timeZone = tz,
            nonWorkedShifts = nonWorkedShifts
        )
        assertEquals(2, rotatorSummary.totalRotatorDrawsCount)
        assertEquals(240.0, rotatorSummary.totalRotatorShiftDiscount, 0.001)

        val summary = SellerFinanzasEngine.computeCommissionSummary(
            seller = fixedSeller,
            filteredRows = rows,
            startDateMillis = null,
            endDateMillis = null,
            substituteShifts = emptyList(),
            internalLoans = loans,
            payrollReceipts = emptyList(),
            timeZone = tz,
            rotatorSummary = rotatorSummary,
            nonWorkedShifts = nonWorkedShifts,
            orderedBoothDraws = orderedDraws,
            drawIdFilter = ""
        )

        assertTrue(summary.isFixedSalary)
        assertEquals(3, summary.totalDraws)
        assertEquals(350.0, summary.fixedShiftGrossEarned, 0.001)
        assertEquals(2, summary.fixedRotatorShiftsDiscountCount)
        assertEquals(240.0, summary.fixedRotatorShiftsDiscountTotal, 0.001)
        assertEquals(590.0, summary.fixedBoothTotalEquivalent, 0.001)
        assertEquals(90.0, summary.activeLoanInstallmentDeduction, 0.001)
        assertEquals(300.0, summary.activeLoanRemainingBalance, 0.001)
        // Net payable = 350 (shifts sold) - 90 (loan installment) = 260 (equals 590 - 240 - 90)
        assertEquals(260.0, summary.fixedEstimatedNetPayable, 0.001)
        assertEquals(260.0, summary.estimatedNetCommissionPayable, 0.001)
    }
}
