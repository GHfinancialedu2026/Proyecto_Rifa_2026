package com.example

import com.example.data.local.*
import com.example.data.repository.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class AdminFinancesEngineTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Managua")
    private val tenantId = "TENANT_INTERNAL"

    private fun sampleAdmin(
        commissionPct: Double = 10.0,
        operationalPct: Double = 4.0
    ): UserEntity = UserEntity(
        id = "admin-1",
        tenantId = tenantId,
        username = "admin1",
        fullName = "Carlos Admin",
        role = UserRole.ADMINISTRATOR.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "000000",
        compensationType = CompensationType.PERCENTAGE.name,
        commissionPct = commissionPct,
        operationalExpensePct = operationalPct
    )

    private fun sampleBooth(id: String, name: String, sellerId: String): BoothEntity = BoothEntity(
        id = id,
        tenantId = tenantId,
        name = name,
        boothCode = id.uppercase(),
        location = "Centro",
        salesLimit = 50_000.0,
        baselineSalesLimit = 50_000.0,
        permittedDrawIdsCsv = "",
        adminId = "admin-1",
        assignedSellerId = sellerId
    )

    private fun sampleTicket(
        id: String,
        boothId: String,
        drawId: String,
        amount: Double,
        createdAt: Long,
        prizeAmount: Double = 0.0
    ): TicketSaleEntity = TicketSaleEntity(
        id = id,
        ticketFolioUuid = "folio-$id",
        tenantId = tenantId,
        drawId = drawId,
        boothId = boothId,
        sellerId = "seller-1",
        customerNameEnc = "c",
        customerPhoneEnc = "p",
        number = "42",
        amount = amount,
        paymentMethod = PaymentMethod.CASH.name,
        qrCodeHash = "QR-$id",
        physicalPrinted = true,
        prizeAmount = prizeAmount,
        createdAt = createdAt
    )

    private fun sampleDiscount(
        id: String,
        boothId: String,
        amount: Double,
        dayKey: String,
        millis: Long,
        type: InvoiceDiscountType = InvoiceDiscountType.ALQUILER
    ): CollectionInvoiceDiscountEntity = CollectionInvoiceDiscountEntity(
        id = id,
        tenantId = tenantId,
        invoiceId = "inv-1",
        invoiceFolio = "FAC-001",
        discountDateKey = dayKey,
        discountDateMillis = millis,
        discountType = type.name,
        discountTypeLabel = type.labelEs,
        amount = amount,
        boothId = boothId,
        boothName = "Puesto $boothId",
        adminId = "admin-1",
        adminName = "Carlos Admin",
        detailedByUserId = "seller-1",
        detailedByName = "Ana Vendedora",
        detailedByRole = UserRole.SELLER.name
    )

    @Test
    fun operationalSurplus_addsToAdminSalesCommissionPay() {
        val admin = sampleAdmin(commissionPct = 10.0, operationalPct = 5.0)
        val booths = listOf(
            sampleBooth("b1", "Puesto Norte", "s1"),
            sampleBooth("b2", "Puesto Sur", "s2")
        )
        val draws = listOf(
            DrawEntity(id = "d1", tenantId = tenantId, name = "Mañana", colorHex = 0xFF000000, cutoffTime = "11:00"),
            DrawEntity(id = "d2", tenantId = tenantId, name = "Tarde", colorHex = 0xFF000000, cutoffTime = "15:00")
        )
        val day1Ms = AdminProjectionsEngine.dayStartMillis("2026-12-10", tz) + 36_000_000L
        val day2Ms = AdminProjectionsEngine.dayStartMillis("2026-12-11", tz) + 36_000_000L
        val tickets = listOf(
            sampleTicket("t1", "b1", "d1", 4000.0, day1Ms),
            sampleTicket("t2", "b1", "d2", 2000.0, day1Ms),
            sampleTicket("t3", "b2", "d1", 4000.0, day2Ms)
        )
        // Total sales = 10,000 -> Sales commission (10%) = 1,000; Operational commission (5%) = 500
        // Discounts = 200 -> Operational balance = +300 (SURPLUS) -> Net pay = 1,000 + 300 = 1,300
        val discounts = listOf(
            sampleDiscount("disc-1", "b1", 200.0, "2026-12-10", day1Ms)
        )

        val report = AdminFinancesEngine.buildReport(
            admin = admin,
            tenantId = tenantId,
            scopedBooths = booths,
            users = emptyList(),
            draws = draws,
            tickets = tickets,
            collectionInvoices = emptyList(),
            collectionDiscounts = discounts,
            rangeStartDateKey = "2026-12-10",
            rangeEndDateKey = "2026-12-11",
            selectedBoothId = null,
            goalConfig = AdminProjectionGoalConfig(
                targetPaymentAmount = 800.0,
                goalStartDateKey = "2026-12-10",
                goalEndDateKey = "2026-12-11",
                goalBasis = ProjectionGoalBasis.COMMISSION_PAY_ONLY
            ),
            serverNowMillis = day2Ms,
            timeZone = tz
        )

        assertEquals(10_000.0, report.totalSales, 0.01)
        assertEquals(5_000.0, report.averageSalesPerBooth, 0.01) // 10,000 / 2 booths
        assertEquals(3, report.totalShiftOccurrencesCount) // (day1,d1), (day1,d2), (day2,d1)
        assertEquals(3_333.33, report.averageSalesPerShift, 0.01)
        assertEquals(1_000.0, report.generatedSalesCommissionPay, 0.01)
        assertEquals(500.0, report.generatedOperationalCommission, 0.01)
        assertEquals(200.0, report.totalDiscountsAmount, 0.01)
        assertEquals(300.0, report.operationalBalance, 0.01)
        assertEquals(OperationalBalanceStatus.SURPLUS, report.operationalBalanceStatus)
        assertEquals(1_300.0, report.netFinalAdminPay, 0.01)
        assertEquals(ProjectionAchievementStatus.ACHIEVED, report.projectionStatus)
        assertEquals(125.0, report.projectionAchievedPct, 0.01)
    }

    @Test
    fun operationalDeficit_deductsLossFromAdminSalesCommissionPay_andMarksProjectionNotAchieved() {
        val admin = sampleAdmin(commissionPct = 10.0, operationalPct = 3.0)
        val booths = listOf(sampleBooth("b1", "Puesto Central", "s1"))
        val draws = listOf(
            DrawEntity(id = "d1", tenantId = tenantId, name = "Noche", colorHex = 0xFF000000, cutoffTime = "21:00")
        )
        val dayMs = AdminProjectionsEngine.dayStartMillis("2026-12-05", tz) + 36_000_000L
        val nowAfterGoalMs = AdminProjectionsEngine.dayStartMillis("2026-12-14", tz) + 36_000_000L
        val tickets = listOf(
            sampleTicket("t1", "b1", "d1", 5000.0, dayMs)
        )
        // Total sales = 5,000 -> Sales commission (10%) = 500; Operational commission (3%) = 150
        // Discounts = 400 -> Operational balance = -250 (DEFICIT) -> Net pay = 500 - 250 = 250
        val discounts = listOf(
            sampleDiscount("disc-1", "b1", 250.0, "2026-12-05", dayMs, InvoiceDiscountType.ALQUILER),
            sampleDiscount("disc-2", "b1", 150.0, "2026-12-05", dayMs, InvoiceDiscountType.ENERGIA)
        )

        val report = AdminFinancesEngine.buildReport(
            admin = admin,
            tenantId = tenantId,
            scopedBooths = booths,
            users = emptyList(),
            draws = draws,
            tickets = tickets,
            collectionInvoices = emptyList(),
            collectionDiscounts = discounts,
            rangeStartDateKey = "2026-12-01",
            rangeEndDateKey = "2026-12-10",
            selectedBoothId = "b1",
            goalConfig = AdminProjectionGoalConfig(
                targetPaymentAmount = 1000.0,
                goalStartDateKey = "2026-12-01",
                goalEndDateKey = "2026-12-10",
                goalBasis = ProjectionGoalBasis.COMMISSION_PAY_ONLY
            ),
            serverNowMillis = nowAfterGoalMs,
            timeZone = tz
        )

        assertEquals(500.0, report.generatedSalesCommissionPay, 0.01)
        assertEquals(150.0, report.generatedOperationalCommission, 0.01)
        assertEquals(400.0, report.totalDiscountsAmount, 0.01)
        assertEquals(-250.0, report.operationalBalance, 0.01)
        assertEquals(OperationalBalanceStatus.DEFICIT, report.operationalBalanceStatus)
        assertEquals(250.0, report.netFinalAdminPay, 0.01)
        assertTrue(report.operationalConsumptionPct > 200.0)
        assertEquals(ProjectionAchievementStatus.NOT_ACHIEVED, report.projectionStatus)
        assertEquals(50.0, report.projectionAchievedPct, 0.01)
        assertEquals(2, report.discountCategoryRows.size)
    }
}
