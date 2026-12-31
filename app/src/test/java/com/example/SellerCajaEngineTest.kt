package com.example

import com.example.data.local.*
import com.example.data.repository.CajaDrawCollectionStatus
import com.example.data.repository.CajaDrawStatusFilter
import com.example.data.repository.SellerCajaEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SellerCajaEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun epochAt(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance(tz).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleBooth(id: String, code: String, name: String) = BoothEntity(
        id = id,
        tenantId = "t1",
        boothCode = code,
        name = name,
        location = "Centro",
        adminId = "admin1",
        assignedSellerId = "seller1",
        salesLimit = 500.0,
        baselineSalesLimit = 500.0,
        permittedDrawIdsCsv = "d_11am,d_3pm"
    )

    private fun sampleUser(id: String, name: String, role: UserRole) = UserEntity(
        id = id,
        tenantId = "t1",
        username = id,
        fullName = name,
        role = role.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "123456"
    )

    @Test
    fun aggregatesSellerAndRotatorDrawsForAssignedBoothAndComputesPositiveAndNegativeCajaEnMano() {
        val nowMillis = epochAt(2026, Calendar.NOVEMBER, 30, 16, 0)
        val day1Ts = epochAt(2026, Calendar.NOVEMBER, 29, 10, 15)
        val day2Ts = epochAt(2026, Calendar.NOVEMBER, 30, 10, 20)

        val booth1 = sampleBooth("b1", "P-01", "Puesto Central")
        val booth2 = sampleBooth("b2", "P-02", "Otro Puesto")
        val seller = sampleUser("seller1", "Ana Vendedora", UserRole.SELLER)
        val rotator = sampleUser("rot1", "Luis Rotador", UserRole.ROTATOR)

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

        // Day 1 (2026-11-29) on booth1: BOTH seller AND rotator sold in draw 11 AM (COLLECTED)
        // Sales: 500 (seller) + 300 (rotator) = 800; Prizes: 0 + 350 = 350 -> Caja en mano = +450 (Positive/Green)
        // Day 2 (2026-11-30) on booth1: draw 3 PM (PENDING)
        // Sales: 200; Prize: 700 -> Caja en mano = -500 (Negative/Red)
        // Other booth2 record must be excluded!
        val persisted = listOf(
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
                totalSold = 500.0,
                playCount = 10,
                winningNumber = "07",
                equivalentPrize = 0.0,
                winningPlayCount = 0,
                collectionStatus = "COLLECTED"
            ),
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
                shiftDateMillis = day1Ts + 10_000L,
                totalSold = 300.0,
                playCount = 6,
                winningNumber = "07",
                equivalentPrize = 350.0,
                winningPlayCount = 1,
                collectionStatus = "COLLECTED"
            ),
            FinishedDrawRecordEntity(
                id = "d_3pm_b1_seller1_2026-11-30",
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
                sellerId = "seller1",
                sellerName = "Ana Vendedora",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-30",
                shiftDateMillis = day2Ts,
                totalSold = 200.0,
                playCount = 4,
                winningNumber = "42",
                equivalentPrize = 700.0,
                winningPlayCount = 1,
                collectionStatus = "PENDING"
            ),
            // Different booth -> MUST NOT be included in booth1 Caja
            FinishedDrawRecordEntity(
                id = "d_11am_b2_seller1_2026-11-29",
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
                sellerId = "seller1",
                sellerName = "Ana Vendedora",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = day1Ts,
                totalSold = 9999.0,
                playCount = 50,
                winningNumber = "07",
                equivalentPrize = 0.0,
                winningPlayCount = 0,
                collectionStatus = "PENDING"
            )
        )

        val rows = SellerCajaEngine.buildBoothDrawRows(
            booth = booth1,
            tenantId = "t1",
            persistedFinishedRecords = persisted,
            draws = listOf(draw11, draw3),
            booths = listOf(booth1, booth2),
            users = listOf(seller, rotator),
            tickets = emptyList(),
            dailyRegistry = emptyList(),
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        // Booth1 has 2 combined draws (11 AM on Nov 29 combining seller + rotator, and 3 PM on Nov 30)
        assertEquals(2, rows.size)

        val collectedRows = SellerCajaEngine.filterBoothDrawRows(
            rows = rows,
            startDateMillis = null,
            endDateMillis = null,
            statusFilter = CajaDrawStatusFilter.COLLECTED,
            timeZone = tz
        )
        assertEquals(1, collectedRows.size)
        val combinedDay1 = collectedRows.first()
        assertEquals("07", combinedDay1.winningNumber)
        assertEquals(800.0, combinedDay1.totalSales, 0.001)
        assertEquals(350.0, combinedDay1.totalPrize, 0.001)
        assertEquals(2, combinedDay1.operatorSummaries.size)
        assertEquals(CajaDrawCollectionStatus.COLLECTED, combinedDay1.collectionStatus)

        val collectedSummary = SellerCajaEngine.computeSummary(collectedRows, rows)
        assertEquals(1, collectedSummary.totalDraws)
        assertEquals(300.0, collectedSummary.rotatorNetMovement, 0.001)
        assertEquals(150.0, collectedSummary.cajaEnMano, 0.001) // 800 - 350 - 300 (rotator) = +150 Positive

        val pendingRows = SellerCajaEngine.filterBoothDrawRows(
            rows = rows,
            startDateMillis = day2Ts,
            endDateMillis = day2Ts,
            statusFilter = CajaDrawStatusFilter.PENDING,
            timeZone = tz
        )
        assertEquals(1, pendingRows.size)
        val pendingSummary = SellerCajaEngine.computeSummary(pendingRows, rows)
        assertEquals(200.0, pendingSummary.totalSales, 0.001)
        assertEquals(700.0, pendingSummary.totalPrizes, 0.001)
        assertEquals(-500.0, pendingSummary.cajaEnMano, 0.001) // Negative -> Red

        // Combined ALL summary: sales 1000 - prizes 1050 - rotator 300 = -350
        val allSummary = SellerCajaEngine.computeSummary(rows, rows)
        assertEquals(2, allSummary.totalDraws)
        assertEquals(1000.0, allSummary.totalSales, 0.001)
        assertEquals(1050.0, allSummary.totalPrizes, 0.001)
        assertEquals(300.0, allSummary.rotatorNetMovement, 0.001)
        assertEquals(-350.0, allSummary.cajaEnMano, 0.001)
    }

    @Test
    fun findsPendingPayoutTicketsOnlyInAdminCollectedDrawsForAssignedBoothIncludingRotatorSales() {
        val nowMillis = epochAt(2026, Calendar.NOVEMBER, 30, 16, 0)
        val day1Ts = epochAt(2026, Calendar.NOVEMBER, 29, 10, 15)
        val day2Ts = epochAt(2026, Calendar.NOVEMBER, 30, 10, 20)

        val booth1 = sampleBooth("b1", "P-01", "Puesto Central")
        val seller = sampleUser("seller1", "Ana Vendedora", UserRole.SELLER)
        val rotator = sampleUser("rot1", "Luis Rotador", UserRole.ROTATOR)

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
            // COLLECTED draw on Nov 29 (winning #07)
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
                shiftDateMillis = day1Ts,
                totalSold = 100.0,
                playCount = 2,
                winningNumber = "07",
                equivalentPrize = 1400.0,
                winningPlayCount = 2,
                collectionStatus = "COLLECTED"
            ),
            // PENDING draw on Nov 30 (winning #42) -> its unpaid tickets must NOT appear in "Sorteos Cobrados" list
            FinishedDrawRecordEntity(
                id = "d_3pm_b1_seller1_2026-11-30",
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
                sellerId = "seller1",
                sellerName = "Ana Vendedora",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-30",
                shiftDateMillis = day2Ts,
                totalSold = 50.0,
                playCount = 1,
                winningNumber = "42",
                equivalentPrize = 700.0,
                winningPlayCount = 1,
                collectionStatus = "PENDING"
            )
        )

        val tickets = listOf(
            // 1. Rotator winning ticket in COLLECTED draw, PENDING_PAYOUT -> MUST BE INCLUDED
            TicketSaleEntity(
                id = "tk-rot-pending",
                ticketFolioUuid = "folio-rot-pending-1111",
                tenantId = "t1",
                drawId = "d_11am",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "rot1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "07",
                amount = 10.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "PR1-ROT-PEND",
                physicalPrinted = true,
                isPrizePaid = false,
                prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
                prizeAmount = 700.0,
                createdAt = day1Ts
            ),
            // 2. Seller winning ticket in COLLECTED draw, ALREADY PAID -> MUST BE EXCLUDED
            TicketSaleEntity(
                id = "tk-sel-paid",
                ticketFolioUuid = "folio-sel-paid-2222",
                tenantId = "t1",
                drawId = "d_11am",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "seller1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "07",
                amount = 10.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "PR1-SEL-PAID",
                physicalPrinted = true,
                shiftState = ShiftAccountingState.SETTLED.name,
                isPrizePaid = true,
                prizePayoutStatus = PrizePayoutStatus.PAID.name,
                prizeAmount = 700.0,
                createdAt = day1Ts + 1000L
            ),
            // 3. Winning ticket in PENDING (uncollected) draw -> MUST BE EXCLUDED
            TicketSaleEntity(
                id = "tk-uncollected-draw",
                ticketFolioUuid = "folio-uncollected-3333",
                tenantId = "t1",
                drawId = "d_3pm",
                boothId = "b1",
                boothCode = "P-01",
                boothName = "Puesto Central",
                sellerId = "seller1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "42",
                amount = 10.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "PR1-UNCOLL",
                physicalPrinted = true,
                isPrizePaid = false,
                prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
                prizeAmount = 700.0,
                createdAt = day2Ts
            )
        )

        val rows = SellerCajaEngine.buildBoothDrawRows(
            booth = booth1,
            tenantId = "t1",
            persistedFinishedRecords = persisted,
            draws = listOf(draw11, draw3),
            booths = listOf(booth1),
            users = listOf(seller, rotator),
            tickets = tickets,
            dailyRegistry = emptyList(),
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        val pendingInCollected = SellerCajaEngine.findPendingPayoutTicketsInCollectedDraws(
            booth = booth1,
            tenantId = "t1",
            allBoothDrawRows = rows,
            tickets = tickets,
            draws = listOf(draw11, draw3),
            users = listOf(seller, rotator),
            dailyRegistry = emptyList(),
            persistedFinishedRecords = persisted,
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        assertEquals(1, pendingInCollected.size)
        val item = pendingInCollected.first()
        assertEquals("folio-rot-pending-1111", item.folioUuid)
        assertEquals("07", item.winningNumber)
        assertEquals("Luis Rotador", item.sellerName)
        assertEquals("Rotador", item.sellerRoleLabel)
        assertEquals(700.0, item.prizeAmount, 0.001)
        assertTrue(item.drawDateKey == "2026-11-29")
    }

    @Test
    fun computeCollectedSettlementSummary_aggregatesBalanceAdminCashSellerPayAndDiscounts() {
        val positiveRow = com.example.data.repository.BoothCajaDrawRow(
            rowKey = "d1_2026-11-28",
            drawId = "d1",
            drawName = "Diaria 11 AM",
            drawColorHex = 0xFF006D77,
            cutoffTime = "11:00",
            payoutMultiplier = 70.0,
            shiftDayKey = "2026-11-28",
            shiftDateMillis = 1_764_340_000_000L,
            displayDate = "28/11/2026",
            shortDisplayDate = "28/11/26",
            winningNumber = "14",
            totalSales = 1000.0,
            totalPrize = 300.0,
            collectionStatus = com.example.data.repository.CajaDrawCollectionStatus.COLLECTED,
            playCount = 12,
            winningPlayCount = 1
        )
        val negativeRow = com.example.data.repository.BoothCajaDrawRow(
            rowKey = "d2_2026-11-29",
            drawId = "d2",
            drawName = "Diaria 3 PM",
            drawColorHex = 0xFF006D77,
            cutoffTime = "15:00",
            payoutMultiplier = 70.0,
            shiftDayKey = "2026-11-29",
            shiftDateMillis = 1_764_426_400_000L,
            displayDate = "29/11/2026",
            shortDisplayDate = "29/11/26",
            winningNumber = "22",
            totalSales = 400.0,
            totalPrize = 700.0,
            collectionStatus = com.example.data.repository.CajaDrawCollectionStatus.COLLECTED,
            playCount = 6,
            winningPlayCount = 1
        )

        val positiveInv = CollectionInvoiceEntity(
            id = "inv-1",
            invoiceFolio = "FAC-20261128-001",
            tenantId = "t1",
            adminId = "adm-1",
            adminName = "Admin Norte",
            boothId = "b1",
            boothName = "Puesto Central",
            sellerId = "s1",
            sellerName = "Ana",
            sellerCompensationType = CompensationType.PERCENTAGE.name,
            sellerCommissionPct = 10.0,
            pendingDrawsCount = 1,
            includedDrawKeysCsv = "d1|2026-11-28",
            totalSales = 1000.0,
            totalPrizes = 300.0,
            sellerCommissionAmount = 100.0,
            rawBalanceAfterCommission = 600.0,
            isNegativeBalance = false,
            sellerDiscountAmount = 150.0,
            sellerDiscountDetail = "Alquiler",
            finalPayableAmount = 450.0,
            adminCashInflowAmount = 450.0,
            adminCashOutflowAmount = 0.0,
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name
        )
        val negativeInv = CollectionInvoiceEntity(
            id = "inv-2",
            invoiceFolio = "FAC-20261129-002",
            tenantId = "t1",
            adminId = "adm-1",
            adminName = "Admin Norte",
            boothId = "b1",
            boothName = "Puesto Central",
            sellerId = "s1",
            sellerName = "Ana",
            sellerCompensationType = CompensationType.PERCENTAGE.name,
            sellerCommissionPct = 10.0,
            pendingDrawsCount = 1,
            includedDrawKeysCsv = "d2|2026-11-29",
            totalSales = 400.0,
            totalPrizes = 700.0,
            sellerCommissionAmount = 40.0,
            rawBalanceAfterCommission = -340.0,
            isNegativeBalance = true,
            adminNegativeCoverAmount = 340.0,
            sellerDiscountAmount = 0.0,
            finalPayableAmount = 0.0,
            adminCashInflowAmount = 0.0,
            adminCashOutflowAmount = 340.0,
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name
        )

        val result = SellerCajaEngine.computeCollectedSettlementSummary(
            collectedRows = listOf(positiveRow, negativeRow),
            paidInvoices = listOf(positiveInv, negativeInv),
            sellerCompensationType = CompensationType.PERCENTAGE,
            sellerCommissionPct = 10.0
        )

        // Balance = (1000 + 400) - (300 + 700) = 400.0
        assertEquals(400.0, result.salesMinusPrizesBalance, 0.001)
        // Delivered to Admin = 450.0, Left by Admin = 340.0
        assertEquals(450.0, result.deliveredToAdminAmount, 0.001)
        assertEquals(340.0, result.leftByAdminToSellerAmount, 0.001)
        // Seller pay generated = 100.0 + 40.0 = 140.0
        assertEquals(140.0, result.sellerPayGeneratedAmount, 0.001)
        // Discounts = 150.0
        assertEquals(150.0, result.totalSellerDiscountAmount, 0.001)
        assertEquals(2, result.matchedInvoiceCount)
    }
}

