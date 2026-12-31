package com.example

import com.example.data.local.*
import com.example.data.repository.CajaDrawCollectionStatus
import com.example.data.repository.PendingPayoutInCollectedDrawTicket
import com.example.data.repository.SellerCajaEngine
import com.example.security.SecurityConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class SellerCajaAccountingOverviewTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Managua")
    private val nowMs: Long = 1797343200000L // 2026-12-15 08:00 local

    private fun sampleBooth(sellerId: String): BoothEntity = BoothEntity(
        id = "booth-1",
        boothCode = "PST-0001",
        tenantId = SecurityConstants.TENANT_INTERNAL,
        adminId = "admin-1",
        name = "Puesto Central",
        location = "Centro",
        assignedSellerId = sellerId,
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "draw-1,draw-2"
    )

    private fun sampleSeller(
        compType: CompensationType = CompensationType.PERCENTAGE,
        commissionPct: Double = 10.0
    ): UserEntity = UserEntity(
        id = "seller-1",
        tenantId = SecurityConstants.TENANT_INTERNAL,
        username = "vendedor1",
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "000000",
        fullName = "Juan Vendedor",
        role = UserRole.SELLER.name,
        compensationType = compType.name,
        commissionPct = commissionPct,
        administratorId = "admin-1"
    )

    private fun sampleDraw(id: String, name: String, winningNumber: String): DrawEntity = DrawEntity(
        id = id,
        tenantId = SecurityConstants.TENANT_INTERNAL,
        name = name,
        colorHex = 0xFF006D77,
        cutoffTime = "11:00",
        payoutMultiplier = 80.0,
        winningNumber = winningNumber,
        isClosed = true
    )

    @Test
    fun computeSellerAccountingOverview_positiveCashInHand_computesAllFiveTotalsAccurately() {
        val seller = sampleSeller(CompensationType.PERCENTAGE, 10.0)
        val booth = sampleBooth(seller.id)
        val drawUncollected = sampleDraw("draw-1", "Diaria 11AM", "25")
        val drawCollected = sampleDraw("draw-2", "Diaria 3PM", "40")

        // Uncollected draw: total sales = 1000, winning tickets = 2 (one PAID = 160, one PENDING = 80 -> total prize = 240)
        // Commission = 10% of 1000 = 100
        // Cash in hand to withdraw = 1000 - 240 - 100 = +660 (positive -> Green highlight)
        // Collected draw: 1 unpaid winning ticket of 400
        val finishedRecords = listOf(
            FinishedDrawRecordEntity(
                id = "draw-1_booth-1_seller-1_2026-12-15",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = drawUncollected.id,
                drawName = drawUncollected.name,
                drawColorHex = drawUncollected.colorHex,
                cutoffTime = drawUncollected.cutoffTime,
                payoutMultiplier = 80.0,
                raffleName = "La Suerte",
                boothId = booth.id,
                boothName = booth.name,
                adminId = "admin-1",
                adminName = "Admin",
                sellerId = seller.id,
                sellerName = seller.fullName,
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-12-15",
                shiftDateMillis = nowMs,
                totalSold = 1000.0,
                playCount = 10,
                winningNumber = "25",
                equivalentPrize = 240.0,
                winningPlayCount = 2,
                collectionStatus = "PENDING",
                finalizedAt = nowMs
            ),
            FinishedDrawRecordEntity(
                id = "draw-2_booth-1_seller-1_2026-12-15",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = drawCollected.id,
                drawName = drawCollected.name,
                drawColorHex = drawCollected.colorHex,
                cutoffTime = drawCollected.cutoffTime,
                payoutMultiplier = 80.0,
                raffleName = "La Suerte",
                boothId = booth.id,
                boothName = booth.name,
                adminId = "admin-1",
                adminName = "Admin",
                sellerId = seller.id,
                sellerName = seller.fullName,
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-12-15",
                shiftDateMillis = nowMs,
                totalSold = 500.0,
                playCount = 5,
                winningNumber = "40",
                equivalentPrize = 400.0,
                winningPlayCount = 1,
                collectionStatus = "COLLECTED",
                finalizedAt = nowMs
            )
        )

        val tickets = listOf(
            // Paid winning ticket in uncollected draw (bet 2 * 80 = 160)
            TicketSaleEntity(
                id = "t1",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                ticketFolioUuid = "folio-1",
                drawId = drawUncollected.id,
                boothId = booth.id,
                boothCode = booth.boothCode,
                sellerId = seller.id,
                customerCode = "C1",
                customerNameEnc = "enc",
                customerPhoneEnc = "enc",
                number = "25",
                amount = 2.0,
                paymentMethod = PaymentMethod.CASH.name,
                physicalPrinted = true,
                prizeAmount = 160.0,
                declaredWinningNumber = "25",
                isPrizePaid = true,
                prizePayoutStatus = PrizePayoutStatus.PAID.name,
                createdAt = nowMs,
                qrCodeHash = "qr1"
            ),
            // Unpaid winning ticket in uncollected draw (bet 1 * 80 = 80)
            TicketSaleEntity(
                id = "t2",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                ticketFolioUuid = "folio-2",
                drawId = drawUncollected.id,
                boothId = booth.id,
                boothCode = booth.boothCode,
                sellerId = seller.id,
                customerCode = "C2",
                customerNameEnc = "enc",
                customerPhoneEnc = "enc",
                number = "25",
                amount = 1.0,
                paymentMethod = PaymentMethod.CASH.name,
                physicalPrinted = true,
                prizeAmount = 80.0,
                declaredWinningNumber = "25",
                isPrizePaid = false,
                prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
                createdAt = nowMs,
                qrCodeHash = "qr2"
            ),
            // Non-winning sales in uncollected draw (997)
            TicketSaleEntity(
                id = "t3",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                ticketFolioUuid = "folio-3",
                drawId = drawUncollected.id,
                boothId = booth.id,
                boothCode = booth.boothCode,
                sellerId = seller.id,
                customerCode = "C3",
                customerNameEnc = "enc",
                customerPhoneEnc = "enc",
                number = "10",
                amount = 997.0,
                paymentMethod = PaymentMethod.CASH.name,
                physicalPrinted = true,
                createdAt = nowMs,
                qrCodeHash = "qr3"
            ),
            // Unpaid winning ticket in collected draw (bet 5 * 80 = 400)
            TicketSaleEntity(
                id = "t4",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                ticketFolioUuid = "folio-4",
                drawId = drawCollected.id,
                boothId = booth.id,
                boothCode = booth.boothCode,
                sellerId = seller.id,
                customerCode = "C4",
                customerNameEnc = "enc",
                customerPhoneEnc = "enc",
                number = "40",
                amount = 5.0,
                paymentMethod = PaymentMethod.CASH.name,
                physicalPrinted = true,
                prizeAmount = 400.0,
                declaredWinningNumber = "40",
                isPrizePaid = false,
                prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
                createdAt = nowMs,
                qrCodeHash = "qr4"
            )
        )

        val rows = SellerCajaEngine.buildBoothDrawRows(
            booth = booth,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            persistedFinishedRecords = finishedRecords,
            draws = listOf(drawUncollected, drawCollected),
            booths = listOf(booth),
            users = listOf(seller),
            tickets = tickets,
            dailyRegistry = emptyList(),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        val pendingCollectedTickets = SellerCajaEngine.findPendingPayoutTicketsInCollectedDraws(
            booth = booth,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            allBoothDrawRows = rows,
            tickets = tickets,
            draws = listOf(drawUncollected, drawCollected),
            users = listOf(seller),
            dailyRegistry = emptyList(),
            persistedFinishedRecords = finishedRecords,
            serverNowMillis = nowMs,
            timeZone = tz
        )

        val overview = SellerCajaEngine.computeSellerAccountingOverview(
            allBoothDrawRows = rows,
            pendingTicketsInCollectedDraws = pendingCollectedTickets,
            sellerCompensationType = CompensationType.PERCENTAGE,
            sellerCommissionPct = 10.0
        )

        assertEquals(1, overview.uncollectedDrawsCount)
        assertEquals(1000.0, overview.uncollectedTotalSales, 0.01)
        assertEquals(240.0, overview.uncollectedTotalPrizes, 0.01)
        assertEquals(160.0, overview.uncollectedPaidPrizes, 0.01)
        assertEquals(100.0, overview.uncollectedSalesCommission, 0.01)
        assertEquals(660.0, overview.cashInHandToWithdraw, 0.01)
        assertTrue(overview.isPositive)
        assertFalse(overview.isNegative)
        assertEquals(1, overview.unpaidTicketsInCollectedDrawsCount)
        assertEquals(400.0, overview.unpaidTicketsInCollectedDrawsAmount, 0.01)
    }

    @Test
    fun computeSellerAccountingOverview_negativeCashInHand_flagsNegativeForRedHighlight() {
        val seller = sampleSeller(CompensationType.PERCENTAGE, 10.0)
        val booth = sampleBooth(seller.id)
        val draw = sampleDraw("draw-1", "Diaria 11AM", "25")

        val finishedRecords = listOf(
            FinishedDrawRecordEntity(
                id = "draw-1_booth-1_seller-1_2026-12-15",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = draw.id,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = 80.0,
                raffleName = "La Suerte",
                boothId = booth.id,
                boothName = booth.name,
                adminId = "admin-1",
                adminName = "Admin",
                sellerId = seller.id,
                sellerName = seller.fullName,
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-12-15",
                shiftDateMillis = nowMs,
                totalSold = 500.0,
                playCount = 5,
                winningNumber = "25",
                equivalentPrize = 800.0,
                winningPlayCount = 1,
                collectionStatus = "PENDING",
                finalizedAt = nowMs
            )
        )

        val rows = SellerCajaEngine.buildBoothDrawRows(
            booth = booth,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            persistedFinishedRecords = finishedRecords,
            draws = listOf(draw),
            booths = listOf(booth),
            users = listOf(seller),
            tickets = emptyList(),
            dailyRegistry = emptyList(),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        // 500 - 800 - 50 (10% commission) = -350 -> negative (Red highlight)
        val overview = SellerCajaEngine.computeSellerAccountingOverview(
            allBoothDrawRows = rows,
            pendingTicketsInCollectedDraws = emptyList<PendingPayoutInCollectedDrawTicket>(),
            sellerCompensationType = CompensationType.PERCENTAGE,
            sellerCommissionPct = 10.0
        )

        assertEquals(CajaDrawCollectionStatus.PENDING, rows.first().collectionStatus)
        assertEquals(800.0, overview.uncollectedTotalPrizes, 0.01)
        assertEquals(0.0, overview.uncollectedPaidPrizes, 0.01)
        assertEquals(50.0, overview.uncollectedSalesCommission, 0.01)
        assertEquals(-350.0, overview.cashInHandToWithdraw, 0.01)
        assertTrue(overview.isNegative)
        assertFalse(overview.isPositive)
    }
}
