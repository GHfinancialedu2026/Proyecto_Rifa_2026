package com.example

import com.example.data.local.*
import com.example.data.repository.AdminGOperatEngine
import com.example.data.repository.AdminProjectionsEngine
import com.example.data.repository.GOperatDatePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class AdminGOperatEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun sampleAdmin(operationalPct: Double = 5.0): UserEntity = UserEntity(
        id = "admin-1",
        tenantId = "t-1",
        username = "carlos",
        fullName = "Carlos Admin",
        role = UserRole.ADMINISTRATOR.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "000000",
        compensationType = CompensationType.PERCENTAGE.name,
        commissionPct = 10.0,
        operationalExpensePct = operationalPct
    )

    private fun sampleBooth(id: String, name: String, code: String): BoothEntity = BoothEntity(
        id = id,
        tenantId = "t-1",
        adminId = "admin-1",
        assignedSellerId = "seller-1",
        name = name,
        boothCode = code,
        location = "Centro",
        salesLimit = 50_000.0,
        baselineSalesLimit = 50_000.0,
        permittedDrawIdsCsv = "draw-1"
    )

    private fun sampleTicket(boothId: String, amount: Double, createdAt: Long, isVoided: Boolean = false): TicketSaleEntity =
        TicketSaleEntity(
            id = "tk-$boothId-$createdAt-$amount",
            ticketFolioUuid = "F-$boothId-$createdAt-$amount",
            tenantId = "t-1",
            drawId = "draw-1",
            boothId = boothId,
            sellerId = "seller-1",
            customerNameEnc = "c",
            customerPhoneEnc = "p",
            number = "25",
            amount = amount,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "QR-$createdAt",
            physicalPrinted = true,
            createdAt = createdAt,
            isVoided = isVoided
        )

    @Test
    fun buildReport_detectsNegativeBalanceAndPerBoothLossCorrectly() {
        val admin = sampleAdmin(operationalPct = 5.0)
        val boothA = sampleBooth("b-1", "Puesto Norte", "P01")
        val boothB = sampleBooth("b-2", "Puesto Sur", "P02")

        val day1Ms = AdminProjectionsEngine.dayStartMillis("2026-08-10", tz) + 3_600_000L
        val day2Ms = AdminProjectionsEngine.dayStartMillis("2026-08-12", tz) + 3_600_000L
        val outsideMs = AdminProjectionsEngine.dayStartMillis("2026-07-01", tz) + 3_600_000L

        // Booth A: sales = 10,000 -> 5% op commission = 500
        // Booth B: sales = 2,000 -> 5% op commission = 100
        // Outside ticket should be ignored
        val tickets = listOf(
            sampleTicket("b-1", 6_000.0, day1Ms),
            sampleTicket("b-1", 4_000.0, day2Ms),
            sampleTicket("b-2", 2_000.0, day2Ms),
            sampleTicket("b-2", 9_000.0, outsideMs)
        )

        // Discounts: Booth A = 200, Booth B = 350 (causes Booth B loss!)
        val discounts = listOf(
            CollectionInvoiceDiscountEntity(
                id = "d-1",
                tenantId = "t-1",
                invoiceId = "inv-1",
                invoiceFolio = "FAC-001",
                discountDateKey = "2026-08-10",
                discountDateMillis = day1Ms,
                discountType = InvoiceDiscountType.ALQUILER.name,
                discountTypeLabel = InvoiceDiscountType.ALQUILER.labelEs,
                amount = 200.0,
                detail = "Renta semanal",
                boothId = "b-1",
                boothName = "Puesto Norte",
                adminId = "admin-1",
                adminName = "Carlos Admin",
                detailedByUserId = "seller-1",
                detailedByName = "Juan",
                detailedByRole = UserRole.SELLER.name,
                createdAt = day1Ms
            ),
            CollectionInvoiceDiscountEntity(
                id = "d-2",
                tenantId = "t-1",
                invoiceId = "inv-2",
                invoiceFolio = "FAC-002",
                discountDateKey = "2026-08-12",
                discountDateMillis = day2Ms,
                discountType = InvoiceDiscountType.OTRO.name,
                discountTypeLabel = InvoiceDiscountType.OTRO.labelEs,
                amount = 350.0,
                detail = "Viático extraordinario",
                boothId = "b-2",
                boothName = "Puesto Sur",
                adminId = "admin-1",
                adminName = "Carlos Admin",
                detailedByUserId = "admin-1",
                detailedByName = "Carlos Admin",
                detailedByRole = UserRole.ADMINISTRATOR.name,
                createdAt = day2Ms
            )
        )

        // Paper roll configs: 1000 cm per roll, unitCost = C$ 50.0 per roll
        val rollConfigs = listOf(
            BoothPaperRollConfigEntity(
                boothId = "b-1",
                tenantId = "t-1",
                adminId = "admin-1",
                boothName = "Puesto Norte",
                rollWidthCm = 5.8,
                rollLengthCm = 1000.0,
                assignedRollsCount = 5,
                minRollsThreshold = 1.0,
                totalAssignedCm = 5000.0,
                totalConsumedCm = 500.0,
                unitCostPerRoll = 50.0
            ),
            BoothPaperRollConfigEntity(
                boothId = "b-2",
                tenantId = "t-1",
                adminId = "admin-1",
                boothName = "Puesto Sur",
                rollWidthCm = 5.8,
                rollLengthCm = 1000.0,
                assignedRollsCount = 3,
                minRollsThreshold = 1.0,
                totalAssignedCm = 3000.0,
                totalConsumedCm = 1000.0,
                unitCostPerRoll = 50.0
            )
        )

        // Paper roll consumption logs in period:
        // Booth A = 500 cm -> 0.5 rolls -> C$ 25.0
        // Booth B = 1000 cm -> 1.0 roll -> C$ 50.0
        val rollLogs = listOf(
            PaperRollConsumptionLogEntity(
                id = "rl-1",
                tenantId = "t-1",
                adminId = "admin-1",
                boothId = "b-1",
                boothName = "Puesto Norte",
                sellerId = "seller-1",
                sellerName = "Juan",
                documentType = PaperRollConsumptionLogEntity.DOC_ORIGINAL_TICKET,
                printedCm = 500.0,
                createdAt = day1Ms
            ),
            PaperRollConsumptionLogEntity(
                id = "rl-2",
                tenantId = "t-1",
                adminId = "admin-1",
                boothId = "b-2",
                boothName = "Puesto Sur",
                sellerId = "seller-2",
                sellerName = "Maria",
                documentType = PaperRollConsumptionLogEntity.DOC_ORIGINAL_TICKET,
                printedCm = 1000.0,
                createdAt = day2Ms
            )
        )

        // Utilería expense for Booth B = C$ 100.0
        val utileria = listOf(
            AdminUtileriaExpenseEntity(
                id = "ut-1",
                tenantId = "t-1",
                adminId = "admin-1",
                adminName = "Carlos Admin",
                boothId = "b-2",
                boothName = "Puesto Sur",
                expenseDateKey = "2026-08-12",
                expenseDateMillis = day2Ms,
                itemType = UtileriaItemType.RECARGA.name,
                amount = 100.0,
                description = "Recarga internet",
                createdAt = day2Ms
            )
        )

        val report = AdminGOperatEngine.buildReport(
            admin = admin,
            tenantId = "t-1",
            scopedBooths = listOf(boothA, boothB),
            users = emptyList(),
            tickets = tickets,
            collectionDiscounts = discounts,
            boothPaperRollConfigs = rollConfigs,
            paperRollConsumptionLogs = rollLogs,
            adminPaperRollDistributions = emptyList(),
            adminUtileriaExpenses = utileria,
            rangeStartDateKey = "2026-08-08",
            rangeEndDateKey = "2026-08-14",
            selectedBoothId = null,
            timeZone = tz
        )

        // Totals:
        // Total sales = 12,000 -> Operational commission (5%) = 600
        // Total discounts = 550, Total roll cost = 75, Total utileria = 100 -> Total expenses = 725
        // Operational balance = 600 - 725 = -125 (NEGATIVE!)
        assertEquals(12_000.0, report.totalSales, 0.01)
        assertEquals(600.0, report.generatedOperationalCommission, 0.01)
        assertEquals(550.0, report.totalDiscountsAmount, 0.01)
        assertEquals(75.0, report.totalPaperRollConsumedCost, 0.01)
        assertEquals(1.5, report.totalPaperRollConsumedRolls, 0.001)
        assertEquals(100.0, report.totalUtileriaExpensesAmount, 0.01)
        assertEquals(725.0, report.totalOperationalExpenses, 0.01)
        assertEquals(-125.0, report.operationalBalance, 0.01)
        assertTrue(report.isNegativeBalance)
        assertFalse(report.isPositiveBalance)
        assertEquals(1, report.lossBoothsCount)
        assertEquals(1, report.surplusBoothsCount)

        // Loss booth (Booth B) must be sorted FIRST
        val firstRow = report.boothRows.first()
        assertEquals("b-2", firstRow.boothId)
        assertTrue(firstRow.isLoss)
        assertEquals(100.0, firstRow.generatedOperationalCommission, 0.01)
        assertEquals(500.0, firstRow.totalOperationalExpenses, 0.01)
        assertEquals(-400.0, firstRow.operationalBalance, 0.01)
        assertEquals(25.0, firstRow.expenseToSalesPct, 0.01)

        // Booth A must be in surplus: 500 - 225 = +275
        val secondRow = report.boothRows[1]
        assertEquals("b-1", secondRow.boothId)
        assertFalse(secondRow.isLoss)
        assertEquals(275.0, secondRow.operationalBalance, 0.01)
    }

    @Test
    fun resolvePresetRange_supportsWeekFortnightMonthAndCustom() {
        val nowMs = AdminProjectionsEngine.dayStartMillis("2026-08-30", tz) + 43_200_000L

        val (wStart, wEnd) = AdminGOperatEngine.resolvePresetRange(GOperatDatePreset.WEEK_7, "", "", nowMs, tz)
        assertEquals("2026-08-24", wStart)
        assertEquals("2026-08-30", wEnd)

        val (fStart, fEnd) = AdminGOperatEngine.resolvePresetRange(GOperatDatePreset.FORTNIGHT_15, "", "", nowMs, tz)
        assertEquals("2026-08-16", fStart)
        assertEquals("2026-08-30", fEnd)

        val (mStart, mEnd) = AdminGOperatEngine.resolvePresetRange(GOperatDatePreset.MONTH_30, "", "", nowMs, tz)
        assertEquals("2026-08-01", mStart)
        assertEquals("2026-08-30", mEnd)

        // Swaps inverted custom dates gracefully
        val (cStart, cEnd) = AdminGOperatEngine.resolvePresetRange(GOperatDatePreset.CUSTOM, "2026-08-20", "2026-08-10", nowMs, tz)
        assertEquals("2026-08-10", cStart)
        assertEquals("2026-08-20", cEnd)
    }
}
