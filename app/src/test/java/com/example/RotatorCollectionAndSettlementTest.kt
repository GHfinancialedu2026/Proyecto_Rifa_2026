package com.example

import com.example.data.local.*
import com.example.data.repository.CollectionInvoiceEngine
import com.example.data.repository.RotatorActivityType
import com.example.data.repository.RotatorCollectionEngine
import com.example.data.repository.SellerCajaEngine
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RotatorCollectionAndSettlementTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Managua")
    private val tenantId = "TENANT_INTERNAL"

    private fun dateMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance(tz).apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleAdmin() = UserEntity(
        id = "admin-1",
        tenantId = tenantId,
        username = "admin1",
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "123456",
        fullName = "Carlos Admin",
        role = UserRole.ADMINISTRATOR.name
    )

    private fun sampleCommissionSeller() = UserEntity(
        id = "seller-1",
        tenantId = tenantId,
        username = "vend1",
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "123456",
        fullName = "Ana Vendedora",
        role = UserRole.SELLER.name,
        administratorId = "admin-1",
        compensationType = CompensationType.PERCENTAGE.name,
        commissionPct = 10.0
    )

    private fun sampleRotator() = UserEntity(
        id = "rot-1",
        tenantId = tenantId,
        username = "rotador_juan",
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "123456",
        fullName = "Juan Rotador",
        role = UserRole.ROTATOR.name,
        administratorId = "admin-1",
        createdByUserId = "admin-1",
        whatsappContact = "8888-1234",
        compensationType = CompensationType.FIXED.name,
        commissionPct = 0.0
    )

    private fun sampleBooth() = BoothEntity(
        id = "booth-1",
        tenantId = tenantId,
        name = "Puesto Central",
        boothCode = "P-01",
        location = "Centro",
        adminId = "admin-1",
        assignedSellerId = "seller-1",
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "draw-11am,draw-3pm"
    )

    private fun sampleDraws() = listOf(
        DrawEntity(
            id = "draw-11am",
            tenantId = tenantId,
            name = "Diaria 11 AM",
            colorHex = 0xFF0F766EL,
            cutoffTime = "11:00",
            payoutMultiplier = 80.0
        ),
        DrawEntity(
            id = "draw-3pm",
            tenantId = tenantId,
            name = "Diaria 3 PM",
            colorHex = 0xFF1D4ED8L,
            cutoffTime = "15:00",
            payoutMultiplier = 80.0
        )
    )

    private fun makeTicket(
        id: String,
        folio: String,
        booth: BoothEntity,
        draw: DrawEntity,
        sellerId: String,
        number: String,
        amount: Double,
        createdAt: Long,
        isPrizePaid: Boolean = false,
        prizePaidAt: Long? = null,
        prizePaidByUserId: String = "",
        prizePaidByName: String = "",
        prizePaidAmount: Double = 0.0
    ) = TicketSaleEntity(
        id = id,
        ticketFolioUuid = folio,
        tenantId = tenantId,
        drawId = draw.id,
        boothId = booth.id,
        boothName = booth.name,
        sellerId = sellerId,
        customerNameEnc = "enc",
        customerPhoneEnc = "enc",
        number = number,
        amount = amount,
        paymentMethod = PaymentMethod.CASH.name,
        qrCodeHash = "QR-$folio",
        physicalPrinted = true,
        isPrizePaid = isPrizePaid,
        prizePayoutStatus = if (isPrizePaid) PrizePayoutStatus.PAID.name else PrizePayoutStatus.NONE.name,
        prizePaidAt = prizePaidAt,
        prizePaidByUserId = prizePaidByUserId,
        prizePaidByName = prizePaidByName,
        prizePaidByRole = if (prizePaidByUserId.isNotBlank()) UserRole.ROTATOR.name else "",
        prizePaidAmount = prizePaidAmount,
        createdAt = createdAt
    )

    private fun makeRegistry(
        id: String,
        draw: DrawEntity,
        dateKey: String,
        dateMillis: Long,
        winningNumber: String
    ) = DailyDrawRegistryEntity(
        id = id,
        tenantId = tenantId,
        dailyIdentifier = "$dateKey-${draw.id}",
        drawId = draw.id,
        drawName = draw.name,
        drawColorHex = draw.colorHex,
        cutoffTime = draw.cutoffTime,
        payoutMultiplier = draw.payoutMultiplier,
        maxTotalRiskCap = 100_000.0,
        drawDateKey = dateKey,
        drawDateMillis = dateMillis,
        winningNumber = winningNumber
    )

    @Test
    fun rotatorCollectionWorkspace_calculatesPendingCashTracksMovementsAndPreventsDoubleCollection() {
        val admin = sampleAdmin()
        val seller = sampleCommissionSeller()
        val rotator = sampleRotator()
        val booth = sampleBooth()
        val draws = sampleDraws()
        val draw11 = draws[0]
        val draw3 = draws[1]

        val tDraw1 = dateMillis(2026, Calendar.MAY, 10, 10, 15)
        val tDraw2 = dateMillis(2026, Calendar.MAY, 10, 14, 20)
        val nowMs = dateMillis(2026, Calendar.MAY, 10, 18, 0)

        val sale1 = makeTicket(
            id = "t-rot-1",
            folio = "FOLIO-ROT-001",
            booth = booth,
            draw = draw11,
            sellerId = rotator.id,
            number = "25",
            amount = 500.0,
            createdAt = tDraw1
        )
        val sale2WinnerPaidByRotator = makeTicket(
            id = "t-rot-2",
            folio = "FOLIO-ROT-002",
            booth = booth,
            draw = draw3,
            sellerId = rotator.id,
            number = "07",
            amount = 100.0,
            createdAt = tDraw2,
            isPrizePaid = true,
            prizePaidAt = tDraw2 + 60_000L,
            prizePaidByUserId = rotator.id,
            prizePaidByName = rotator.fullName,
            prizePaidAmount = 200.0
        )
        val deletedReport = DeletedTicketReportEntity(
            id = "del-1",
            tenantId = tenantId,
            ticketFolioUuid = "FOLIO-VOID-001",
            shortTicketId = "VOID001",
            qrCodeHash = "QR-VOID001",
            boothId = booth.id,
            boothName = booth.name,
            boothCode = booth.boothCode,
            drawId = draw11.id,
            drawName = draw11.name,
            drawDateKey = "2026-05-10",
            originalSellerId = rotator.id,
            originalSellerName = rotator.fullName,
            originalSellerRole = UserRole.ROTATOR.name,
            deletedByUserId = rotator.id,
            deletedByName = rotator.fullName,
            deletedByRole = UserRole.ROTATOR.name,
            numbersSummary = "14 x C$20",
            numbersCount = 1,
            totalAmount = 20.0,
            reason = "Error de digitación",
            originalSoldAt = tDraw1,
            deletedAt = tDraw1 + 10_000L
        )

        val registry = listOf(
            makeRegistry("reg-1", draw11, "2026-05-10", tDraw1, "99"),
            makeRegistry("reg-2", draw3, "2026-05-10", tDraw2, "07")
        )

        // Search by name works
        val candidates = RotatorCollectionEngine.buildRotatorCandidateList(
            actor = admin,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            scopedBooths = listOf(booth),
            allBooths = listOf(booth),
            draws = draws,
            tickets = listOf(sale1, sale2WinnerPaidByRotator),
            winningNumberSales = emptyList(),
            deletedTicketReports = listOf(deletedReport),
            assignments = emptyList(),
            dailyRegistry = registry,
            finishedRecords = emptyList(),
            pastCollections = emptyList(),
            searchQuery = "juan",
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertEquals(1, candidates.size)
        assertEquals(600.0, candidates.first().pendingSalesTotal, 0.01)
        assertEquals(200.0, candidates.first().pendingPrizesPaidTotal, 0.01)
        assertEquals(400.0, candidates.first().pendingNetToCollect, 0.01)

        // Full workspace inspection
        val workspace = RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = rotator.id,
            actor = admin,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            scopedBooths = listOf(booth),
            allBooths = listOf(booth),
            draws = draws,
            tickets = listOf(sale1, sale2WinnerPaidByRotator),
            winningNumberSales = emptyList(),
            deletedTicketReports = listOf(deletedReport),
            assignments = emptyList(),
            dailyRegistry = registry,
            finishedRecords = emptyList(),
            pastCollections = emptyList(),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertTrue(workspace.hasPendingCashToCollect)
        assertEquals(2, workspace.pendingDrawRows.size)
        assertEquals(600.0, workspace.pendingTotalSales, 0.01)
        assertEquals(200.0, workspace.pendingTotalPrizesPaid, 0.01)
        assertEquals(400.0, workspace.pendingNetToCollect, 0.01)
        assertEquals(4, workspace.allMovements.size)
        assertEquals(2, workspace.allMovements.count { it.type == RotatorActivityType.SALE })
        assertEquals(1, workspace.allMovements.count { it.type == RotatorActivityType.PRIZE_PAYOUT })
        assertEquals(1, workspace.allMovements.count { it.type == RotatorActivityType.TICKET_VOID })

        // Simulate Administrator receiving the cash and persisting RotatorCashCollectionEntity
        val savedCollection = RotatorCashCollectionEntity(
            id = "crot-1",
            collectionFolio = "CROT-20260510-JUAN-0001",
            tenantId = tenantId,
            adminId = admin.id,
            adminName = admin.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            rotatorUsername = rotator.username,
            boothIdsCsv = booth.id,
            boothNamesSummary = booth.name,
            includedDrawsCount = workspace.pendingDrawRows.size,
            includedDrawKeysCsv = RotatorCollectionEngine.encodeDrawKeys(workspace.pendingDrawRows),
            includedDrawDetailsCsv = RotatorCollectionEngine.encodeDrawDetails(workspace.pendingDrawRows),
            collectedSaleFoliosCsv = workspace.pendingSaleFolios.joinToString(","),
            collectedPaidPrizeFoliosCsv = workspace.pendingPaidPrizeFolios.joinToString(","),
            paidPrizeDetailsCsv = RotatorCollectionEngine.encodePaidPrizeDetails(workspace.pendingPaidWinningTickets),
            totalSoldTicketsCount = workspace.pendingTotalSoldTicketsCount,
            paidWinningTicketsCount = workspace.pendingPaidWinningTickets.size,
            voidedTicketsCount = workspace.pendingVoidedTicketsCount,
            voidedTicketsAmount = workspace.pendingVoidedTicketsAmount,
            totalSales = workspace.pendingTotalSales,
            totalPrizesPaid = workspace.pendingTotalPrizesPaid,
            netCollectedAmount = workspace.pendingNetToCollect,
            adminCashInflowAmount = workspace.pendingNetToCollect,
            adminCashOutflowAmount = 0.0,
            notes = "Entrega verificada en efectivo",
            createdAt = nowMs
        )

        // Printable delivery report lines verification
        val reportLines = RotatorCollectionEngine.buildPrintableDeliveryReportLines(savedCollection, tz)
        assertTrue(reportLines.any { it.contains("CROT-20260510-JUAN-0001") })
        assertTrue(reportLines.any { it.contains("Juan Rotador") })
        assertTrue(reportLines.any { it.contains("Carlos Admin") })
        assertTrue(reportLines.any { it.contains("400.00") })

        // After collection, pending cash must be C$ 0.00 and draws move to collectedDrawRows
        val afterCollection = RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = rotator.id,
            actor = admin,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            scopedBooths = listOf(booth),
            allBooths = listOf(booth),
            draws = draws,
            tickets = listOf(sale1, sale2WinnerPaidByRotator),
            winningNumberSales = emptyList(),
            deletedTicketReports = listOf(deletedReport),
            assignments = emptyList(),
            dailyRegistry = registry,
            finishedRecords = emptyList(),
            pastCollections = listOf(savedCollection),
            serverNowMillis = nowMs + 60_000L,
            timeZone = tz
        )

        assertFalse(afterCollection.hasPendingCashToCollect)
        assertEquals(0.0, afterCollection.pendingNetToCollect, 0.01)
        assertEquals(0, afterCollection.pendingDrawRows.size)
        assertEquals(2, afterCollection.collectedDrawRows.size)
        assertEquals(1, afterCollection.pastCollections.size)
    }

    @Test
    fun commissionSellerCajaAndInvoice_omitsRotatorSalesFromCommissionIncludesAllDrawsAndDeductsRotatorMovement() {
        val admin = sampleAdmin()
        val seller = sampleCommissionSeller() // 10% commission
        val rotator = sampleRotator()
        val booth = sampleBooth()
        val draws = sampleDraws()
        val draw11 = draws[0]
        val draw3 = draws[1]

        val t11am = dateMillis(2026, Calendar.MAY, 10, 10, 30)
        val t3pm = dateMillis(2026, Calendar.MAY, 10, 14, 30)
        val nowMs = dateMillis(2026, Calendar.MAY, 10, 19, 0)

        // Draw 1 (11 AM): Seller sold C$ 1,000 total; winning #12 has C$ 2.50 bet -> C$ 200 prize (80x)
        val sellerTicket1 = makeTicket("t-s-1", "FOLIO-S-001", booth, draw11, seller.id, "12", 2.5, t11am)
        val sellerTicket2 = makeTicket("t-s-2", "FOLIO-S-002", booth, draw11, seller.id, "33", 997.5, t11am + 1_000L)

        // Draw 2 (3 PM): Rotator sold C$ 600 total; winning #45 has C$ 1.25 bet -> C$ 100 prize (80x), PAID by Rotator
        val rotatorTicket1 = makeTicket(
            id = "t-r-1",
            folio = "FOLIO-R-001",
            booth = booth,
            draw = draw3,
            sellerId = rotator.id,
            number = "45",
            amount = 1.25,
            createdAt = t3pm,
            isPrizePaid = true,
            prizePaidAt = t3pm + 120_000L,
            prizePaidByUserId = rotator.id,
            prizePaidByName = rotator.fullName,
            prizePaidAmount = 100.0
        )
        val rotatorTicket2 = makeTicket("t-r-2", "FOLIO-R-002", booth, draw3, rotator.id, "88", 598.75, t3pm + 2_000L)

        val allTickets = listOf(sellerTicket1, sellerTicket2, rotatorTicket1, rotatorTicket2)

        val registry = listOf(
            makeRegistry("reg-11am", draw11, "2026-05-10", t11am, "12"),
            makeRegistry("reg-3pm", draw3, "2026-05-10", t3pm, "45")
        )

        val rotatorCollection = RotatorCashCollectionEntity(
            id = "crot-100",
            collectionFolio = "CROT-20260510-JUAN-0001",
            tenantId = tenantId,
            adminId = admin.id,
            adminName = admin.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            rotatorUsername = rotator.username,
            boothIdsCsv = booth.id,
            boothNamesSummary = booth.name,
            includedDrawsCount = 1,
            includedDrawKeysCsv = "${booth.id}|draw-3pm|2026-05-10",
            collectedSaleFoliosCsv = "FOLIO-R-001,FOLIO-R-002",
            collectedPaidPrizeFoliosCsv = "FOLIO-R-001",
            totalSales = 600.0,
            totalPrizesPaid = 100.0,
            netCollectedAmount = 500.0,
            adminCashInflowAmount = 500.0,
            createdAt = nowMs - 60_000L
        )

        // 1. Verify Seller Caja deducts rotator movement (500) from cajaEnMano
        val cajaRows = SellerCajaEngine.buildBoothDrawRows(
            booth = booth,
            tenantId = tenantId,
            persistedFinishedRecords = emptyList(),
            draws = draws,
            booths = listOf(booth),
            users = listOf(admin, seller, rotator),
            tickets = allTickets,
            dailyRegistry = registry,
            rotatorCashCollections = listOf(rotatorCollection),
            serverNowMillis = nowMs,
            timeZone = tz
        )
        val cajaSummary = SellerCajaEngine.computeSummary(cajaRows, cajaRows)

        assertEquals(2, cajaRows.size) // Both draws included in booth detail
        assertEquals(1600.0, cajaSummary.totalSales, 0.01)
        assertEquals(300.0, cajaSummary.totalPrizes, 0.01)
        assertEquals(1000.0, cajaSummary.sellerOwnSales, 0.01)
        assertEquals(600.0, cajaSummary.rotatorSales, 0.01)
        assertEquals(100.0, cajaSummary.rotatorPrizesPaid, 0.01)
        assertEquals(500.0, cajaSummary.rotatorNetMovement, 0.01)
        // Caja en mano del vendedor = 1600 - 300 - 500 = 800
        assertEquals(800.0, cajaSummary.cajaEnMano, 0.01)

        // 2. Verify Admin-Seller Booth Overview & Invoice calculation
        val overview = CollectionInvoiceEngine.buildBoothOverview(
            booth = booth,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            draws = draws,
            booths = listOf(booth),
            tickets = allTickets,
            dailyRegistry = registry,
            persistedFinishedRecords = emptyList(),
            invoices = emptyList(),
            rotatorCashCollections = listOf(rotatorCollection),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        // All booth pending draws AND all prizes must appear
        assertEquals(2, overview.pendingDrawsCount)
        assertEquals(1600.0, overview.totalPendingSales, 0.01)
        assertEquals(300.0, overview.totalPendingPrizes, 0.01)

        // Commission strictly on seller's own sales (10% of 1000 = 100, NOT 10% of 1600 = 160)
        assertEquals(1000.0, overview.sellerOwnPendingSales, 0.01)
        assertEquals(100.0, overview.sellerCommissionAmount, 0.01)

        // Rotator movement deducted = 600 - 100 = 500
        assertEquals(600.0, overview.rotatorPendingSales, 0.01)
        assertEquals(100.0, overview.rotatorPendingPrizesPaid, 0.01)
        assertEquals(500.0, overview.rotatorNetMovementAmount, 0.01)
        assertTrue(overview.allRotatorDrawsCollectedByAdmin)

        // Payable by Seller = 1600 - 300 - 100 - 500 = 700
        assertEquals(700.0, overview.rawBalanceAfterCommission, 0.01)

        // Settlement & exact cash conservation check:
        // Admin gets 500 (from Rotator) + 700 (from Seller) = 1200 == 1600 - 300 - 100
        val settlement = CollectionInvoiceEngine.calculateSettlement(
            totalSales = overview.totalPendingSales,
            totalPrizes = overview.totalPendingPrizes,
            sellerCommissionAmount = overview.sellerCommissionAmount,
            rotatorMovementDeductionAmount = overview.rotatorNetMovementAmount,
            adminNegativeCoverAmount = 0.0,
            sellerDiscountAmount = 0.0
        )
        assertEquals(700.0, settlement.finalPayableAmount, 0.01)
        assertEquals(1200.0, rotatorCollection.netCollectedAmount + settlement.finalPayableAmount, 0.01)

        // 3. Printable invoice report includes seller-own commission base & rotator deduction
        val invoice = CollectionInvoiceEntity(
            id = "inv-rot-1",
            invoiceFolio = "FAC-20260510-01",
            tenantId = tenantId,
            adminId = admin.id,
            adminName = admin.fullName,
            boothId = booth.id,
            boothName = booth.name,
            boothCode = booth.boothCode,
            sellerId = seller.id,
            sellerName = seller.fullName,
            sellerCompensationType = CompensationType.PERCENTAGE.name,
            sellerCommissionPct = 10.0,
            pendingDrawsCount = overview.pendingDrawsCount,
            totalSales = overview.totalPendingSales,
            sellerOwnSales = overview.sellerOwnPendingSales,
            rotatorSalesAmount = overview.rotatorPendingSales,
            rotatorPrizesPaidAmount = overview.rotatorPendingPrizesPaid,
            rotatorMovementDeductionAmount = overview.rotatorNetMovementAmount,
            rotatorMovementDetail = overview.rotatorMovementDetail,
            totalPrizes = overview.totalPendingPrizes,
            sellerCommissionAmount = overview.sellerCommissionAmount,
            rawBalanceAfterCommission = settlement.rawBalanceAfterCommission,
            finalPayableAmount = settlement.finalPayableAmount,
            adminCashInflowAmount = settlement.adminCashInflowAmount
        )
        val invoiceLines = CollectionInvoiceEngine.buildPrintableReportLines(invoice, UserRole.ADMINISTRATOR, tz)
        assertTrue(invoiceLines.any { it.contains("Venta Propia Vend.") && it.contains("1000.00") })
        assertTrue(invoiceLines.any { it.contains("Ded. Mov. Rotador") && it.contains("500.00") })
        assertTrue(invoiceLines.any { it.contains("TOTAL FACTURA") && it.contains("700.00") })
    }

    @Test
    fun negativeRotatorMovement_addsBackReimbursedCashOnSellerInvoiceSoTotalCashBalances() {
        val settlement = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 1200.0,
            totalPrizes = 500.0,
            sellerCommissionAmount = 100.0,
            rotatorMovementDeductionAmount = -300.0,
            adminNegativeCoverAmount = 0.0,
            sellerDiscountAmount = 0.0
        )
        assertEquals(900.0, settlement.rawBalanceAfterCommission, 0.01)
        assertEquals(900.0, settlement.finalPayableAmount, 0.01)
        assertEquals(600.0, -300.0 + settlement.finalPayableAmount, 0.01)
    }

    @Test
    fun rotatorUnpaidPrizesInPendingDraws_areAddedToSellerInvoiceAsAssumedPrizesAndCollectedDrawsAreExcluded() {
        val admin = sampleAdmin()
        val seller = sampleCommissionSeller() // 10% commission
        val rotator = sampleRotator()
        val booth = sampleBooth()
        val draws = sampleDraws()
        val draw11 = draws[0] // 80x
        val draw3 = draws[1]  // 80x

        val collectedDayTs = dateMillis(2026, Calendar.MAY, 9, 10, 30)
        val pendingDay11Ts = dateMillis(2026, Calendar.MAY, 10, 10, 30)
        val pendingDay3Ts = dateMillis(2026, Calendar.MAY, 10, 14, 30)
        val nowMs = dateMillis(2026, Calendar.MAY, 10, 19, 0)

        // 1) ALREADY COLLECTED draw on May 9 sold by Rotator: winning ticket of C$ 2,400 (30 x 80) STILL UNPAID!
        //    Because this draw is already COLLECTED by Admin, it MUST NOT be included in rotatorPendingPrizesAssumedBySeller.
        val oldCollectedRotatorWin = makeTicket(
            id = "t-old-r1",
            folio = "FOLIO-OLD-R1",
            booth = booth,
            draw = draw11,
            sellerId = rotator.id,
            number = "22",
            amount = 30.0, // prize = 2400, UNPAID
            createdAt = collectedDayTs,
            isPrizePaid = false
        )
        val oldCollectedRecord = FinishedDrawRecordEntity(
            id = "draw-11am_booth-1_rot-1_2026-05-09",
            tenantId = tenantId,
            drawId = draw11.id,
            drawName = draw11.name,
            drawColorHex = draw11.colorHex,
            cutoffTime = draw11.cutoffTime,
            payoutMultiplier = 80.0,
            raffleName = "La Diaria",
            boothId = booth.id,
            boothName = booth.name,
            adminId = admin.id,
            adminName = admin.fullName,
            sellerId = rotator.id,
            sellerName = rotator.fullName,
            sellerRole = UserRole.ROTATOR.name,
            shiftDayKey = "2026-05-09",
            shiftDateMillis = collectedDayTs,
            totalSold = 1000.0,
            playCount = 1,
            winningNumber = "22",
            winningPlayCount = 1,
            equivalentPrize = 2400.0,
            collectionStatus = "COLLECTED"
        )

        // 2) PENDING draw on May 10 (3 PM) sold by Rotator:
        //    Rotator sells 5,000 total; winning #45 has C$ 50 bet -> C$ 4,000 prize (80x), UNPAID by Rotator!
        //    Rotator delivers full 5,000 to Admin -> Seller MUST assume paying the 4,000 prize.
        val pendingRotWin = makeTicket(
            id = "t-p-r1",
            folio = "FOLIO-P-R1",
            booth = booth,
            draw = draw3,
            sellerId = rotator.id,
            number = "45",
            amount = 50.0, // prize = 4000, UNPAID
            createdAt = pendingDay3Ts,
            isPrizePaid = false
        )
        val pendingRotLose = makeTicket(
            id = "t-p-r2",
            folio = "FOLIO-P-R2",
            booth = booth,
            draw = draw3,
            sellerId = rotator.id,
            number = "88",
            amount = 4950.0,
            createdAt = pendingDay3Ts + 1_000L
        )

        // 3) PENDING draw on May 10 (11 AM) sold by Seller:
        //    Seller sells 10,000 total; winning #12 has C$ 12.50 bet -> C$ 1,000 prize (80x)
        val pendingSellerWin = makeTicket(
            id = "t-p-s1",
            folio = "FOLIO-P-S1",
            booth = booth,
            draw = draw11,
            sellerId = seller.id,
            number = "12",
            amount = 12.5, // prize = 1000
            createdAt = pendingDay11Ts
        )
        val pendingSellerLose = makeTicket(
            id = "t-p-s2",
            folio = "FOLIO-P-S2",
            booth = booth,
            draw = draw11,
            sellerId = seller.id,
            number = "33",
            amount = 9987.5,
            createdAt = pendingDay11Ts + 1_000L
        )

        val registry = listOf(
            makeRegistry("reg-old", draw11, "2026-05-09", collectedDayTs, "22"),
            makeRegistry("reg-11", draw11, "2026-05-10", pendingDay11Ts, "12"),
            makeRegistry("reg-3", draw3, "2026-05-10", pendingDay3Ts, "45")
        )

        val rotatorCollection = RotatorCashCollectionEntity(
            id = "crot-5000",
            collectionFolio = "CROT-20260510-JUAN-5000",
            tenantId = tenantId,
            adminId = admin.id,
            adminName = admin.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            rotatorUsername = rotator.username,
            boothIdsCsv = booth.id,
            boothNamesSummary = booth.name,
            includedDrawsCount = 1,
            includedDrawKeysCsv = "${booth.id}|draw-3pm|2026-05-10",
            collectedSaleFoliosCsv = "FOLIO-P-R1,FOLIO-P-R2",
            totalSales = 5000.0,
            totalPrizesPaid = 0.0,
            netCollectedAmount = 5000.0,
            adminCashInflowAmount = 5000.0,
            createdAt = nowMs - 60_000L
        )

        val overview = CollectionInvoiceEngine.buildBoothOverview(
            booth = booth,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            draws = draws,
            booths = listOf(booth),
            tickets = listOf(oldCollectedRotatorWin, pendingRotWin, pendingRotLose, pendingSellerWin, pendingSellerLose),
            dailyRegistry = registry,
            persistedFinishedRecords = listOf(oldCollectedRecord),
            invoices = emptyList(),
            rotatorCashCollections = listOf(rotatorCollection),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        // Strictly 2 pending draws (May 9 collected draw excluded!)
        assertEquals(2, overview.pendingDrawsCount)
        assertEquals(15000.0, overview.totalPendingSales, 0.01)
        assertEquals(10000.0, overview.sellerOwnPendingSales, 0.01)
        assertEquals(5000.0, overview.rotatorPendingSales, 0.01)
        assertEquals(5000.0, overview.rotatorNetMovementAmount, 0.01)

        // Prizes breakdown: 5,000 total = 1,000 Seller own + 4,000 Rotator assumed by Seller (May 9's 2,400 EXCLUDED!)
        assertEquals(5000.0, overview.totalPendingPrizes, 0.01)
        assertEquals(1000.0, overview.sellerOwnPendingPrizes, 0.01)
        assertEquals(4000.0, overview.rotatorPendingPrizesAssumedBySeller, 0.01)
        assertTrue(overview.hasRotatorPrizesAssumedBySeller)
        assertTrue(overview.rotatorPrizesAssumedDetail.contains("4000.00"))
        assertFalse(overview.rotatorPrizesAssumedDetail.contains("2400.00"))

        // Commission 10% ONLY on Seller's 10,000 = 1,000
        assertEquals(1000.0, overview.sellerCommissionAmount, 0.01)

        // Seller pays Admin: 15,000 - 5,000 (prizes) - 1,000 (comm) - 5,000 (rotator handed to Admin) = 4,000!
        // Seller keeps 4,000 to pay Rotator's winners + 1,000 for own winner + 1,000 commission = 6,000 (10,000 - 4,000)
        // Admin total cash = 5,000 (from Rotator) + 4,000 (from Seller) = 9,000 == 15,000 - 5,000 - 1,000!
        assertEquals(4000.0, overview.rawBalanceAfterCommission, 0.01)

        // Verify printable invoice report explicitly shows Pago Prem. Vend. Rotador
        val invoice = CollectionInvoiceEntity(
            id = "inv-rot-4000",
            invoiceFolio = "FAC-20260510-02",
            tenantId = tenantId,
            adminId = admin.id,
            adminName = admin.fullName,
            boothId = booth.id,
            boothName = booth.name,
            boothCode = booth.boothCode,
            sellerId = seller.id,
            sellerName = seller.fullName,
            sellerCompensationType = CompensationType.PERCENTAGE.name,
            sellerCommissionPct = 10.0,
            pendingDrawsCount = overview.pendingDrawsCount,
            totalSales = overview.totalPendingSales,
            sellerOwnSales = overview.sellerOwnPendingSales,
            rotatorSalesAmount = overview.rotatorPendingSales,
            rotatorPrizesPaidAmount = overview.rotatorPendingPrizesPaid,
            rotatorMovementDeductionAmount = overview.rotatorNetMovementAmount,
            rotatorMovementDetail = overview.rotatorMovementDetail,
            totalPrizes = overview.totalPendingPrizes,
            sellerOwnPrizes = overview.sellerOwnPendingPrizes,
            rotatorPrizesAssumedBySellerAmount = overview.rotatorPendingPrizesAssumedBySeller,
            rotatorPrizesAssumedDetail = overview.rotatorPrizesAssumedDetail,
            sellerCommissionAmount = overview.sellerCommissionAmount,
            rawBalanceAfterCommission = overview.rawBalanceAfterCommission,
            finalPayableAmount = 4000.0,
            adminCashInflowAmount = 4000.0
        )
        val lines = CollectionInvoiceEngine.buildPrintableReportLines(invoice, UserRole.ADMINISTRATOR, tz)
        assertTrue(lines.any { it.contains("Pago Prem. Vend. Rotador") && it.contains("4000.00") })

        // Also check pure-Rotator pending booth (Seller sold 0): balance is -4,000 so Admin gives Seller 4,000 to pay winners!
        val pureRotatorOverview = CollectionInvoiceEngine.buildBoothOverview(
            booth = booth,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            draws = draws,
            booths = listOf(booth),
            tickets = listOf(oldCollectedRotatorWin, pendingRotWin, pendingRotLose),
            dailyRegistry = registry,
            persistedFinishedRecords = listOf(oldCollectedRecord),
            invoices = emptyList(),
            rotatorCashCollections = listOf(rotatorCollection),
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertEquals(1, pureRotatorOverview.pendingDrawsCount)
        assertEquals(4000.0, pureRotatorOverview.rotatorPendingPrizesAssumedBySeller, 0.01)
        assertEquals(-4000.0, pureRotatorOverview.rawBalanceAfterCommission, 0.01)
        assertTrue(pureRotatorOverview.isNegativeBalance)
        assertEquals(4000.0, pureRotatorOverview.requiredNegativeCoverAmount, 0.01)
    }

    @Test
    fun rotatorCollectionWorkspace_excludesOpenUnfinishedDrawsFromBillingAndIsolatesThemAsActiveOpenDraws() {
        val admin = sampleAdmin()
        val seller = sampleCommissionSeller()
        val rotator = sampleRotator()
        val booth = sampleBooth()
        val draws = sampleDraws()
        val draw11 = draws[0] // cutoff 11:00
        val draw3 = draws[1]  // cutoff 15:00

        // Current time is 13:30 on May 10:
        // - draw11 (11:00) has ALREADY FINISHED (and has winning number in registry)
        // - draw3 (15:00) is STILL OPEN / IN-PROGRESS (cutoff not reached and no winning number)
        val t11am = dateMillis(2026, Calendar.MAY, 10, 10, 15)
        val t3pm = dateMillis(2026, Calendar.MAY, 10, 13, 0)
        val nowMs = dateMillis(2026, Calendar.MAY, 10, 13, 30)

        val finishedSale = makeTicket("t-fin-1", "FOLIO-FIN-1", booth, draw11, rotator.id, "25", 500.0, t11am)
        val openSale = makeTicket("t-open-1", "FOLIO-OPEN-1", booth, draw3, rotator.id, "40", 900.0, t3pm)

        val registry = listOf(
            makeRegistry("reg-11", draw11, "2026-05-10", t11am, "99")
        )

        val ws = RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = rotator.id,
            actor = admin,
            tenantId = tenantId,
            users = listOf(admin, seller, rotator),
            scopedBooths = listOf(booth),
            allBooths = listOf(booth),
            draws = draws,
            tickets = listOf(finishedSale, openSale),
            winningNumberSales = emptyList(),
            deletedTicketReports = emptyList(),
            assignments = emptyList(),
            dailyRegistry = registry,
            finishedRecords = emptyList(),
            pastCollections = emptyList(),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        // Only the FINISHED 11 AM draw is billable!
        assertEquals(1, ws.pendingDrawRows.size)
        assertEquals("draw-11am", ws.pendingDrawRows.first().drawId)
        assertTrue(ws.pendingDrawRows.first().isDrawFinished)
        assertEquals(500.0, ws.pendingTotalSales, 0.01)
        assertEquals(500.0, ws.pendingNetToCollect, 0.01)
        assertEquals(listOf("FOLIO-FIN-1"), ws.pendingSaleFolios)

        // The OPEN 3 PM draw is isolated in activeOpenDrawRows and NOT billable yet!
        assertEquals(1, ws.activeOpenDrawRows.size)
        assertEquals("draw-3pm", ws.activeOpenDrawRows.first().drawId)
        assertFalse(ws.activeOpenDrawRows.first().isDrawFinished)
        assertEquals(900.0, ws.activeOpenTotalSales, 0.01)
    }

    @Test
    fun rotatorCollectionWorkspace_commissionRotatorAutomaticallyDeductsCommissionOnFinishedDraws() {
        val admin = sampleAdmin()
        val seller = sampleCommissionSeller()
        val commissionRotator = sampleRotator().copy(
            compensationType = CompensationType.PERCENTAGE.name,
            commissionPct = 12.0
        )
        val booth = sampleBooth()
        val draws = sampleDraws()
        val draw11 = draws[0]

        val t11am = dateMillis(2026, Calendar.MAY, 10, 10, 15)
        val nowMs = dateMillis(2026, Calendar.MAY, 10, 18, 0)

        val sale1 = makeTicket("t-com-1", "FOLIO-COM-1", booth, draw11, commissionRotator.id, "12", 1000.0, t11am)
        val sale2Paid = makeTicket(
            id = "t-com-2",
            folio = "FOLIO-COM-2",
            booth = booth,
            draw = draw11,
            sellerId = commissionRotator.id,
            number = "07",
            amount = 500.0,
            createdAt = t11am + 1_000L,
            isPrizePaid = true,
            prizePaidAt = t11am + 3_600_000L,
            prizePaidByUserId = commissionRotator.id,
            prizePaidByName = commissionRotator.fullName,
            prizePaidAmount = 200.0
        )
        val registry = listOf(makeRegistry("reg-11", draw11, "2026-05-10", t11am, "07"))

        val ws = RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = commissionRotator.id,
            actor = admin,
            tenantId = tenantId,
            users = listOf(admin, seller, commissionRotator),
            scopedBooths = listOf(booth),
            allBooths = listOf(booth),
            draws = draws,
            tickets = listOf(sale1, sale2Paid),
            winningNumberSales = emptyList(),
            deletedTicketReports = emptyList(),
            assignments = emptyList(),
            dailyRegistry = registry,
            finishedRecords = emptyList(),
            pastCollections = emptyList(),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        // Sales = 1500, Prizes Paid = 200, Automatic Commission (12% of 1500) = 180
        // Net to Collect = 1500 - 200 - 180 = 1120
        assertTrue(ws.isCommissionRotator)
        assertEquals(12.0, ws.rotatorCommissionPct, 0.01)
        assertEquals(1500.0, ws.pendingTotalSales, 0.01)
        assertEquals(200.0, ws.pendingTotalPrizesPaid, 0.01)
        assertEquals(180.0, ws.pendingCommissionDeduction, 0.01)
        assertEquals(1120.0, ws.pendingNetToCollect, 0.01)

        val liveLines = RotatorCollectionEngine.buildPrintableLivePendingReportLines(ws, nowMs, tz)
        assertTrue(liveLines.any { it.contains("Comisión Rot. (12.0%)") && it.contains("180.00") })
        assertTrue(liveLines.any { it.contains("1120.00") })
    }

    @Test
    fun rotatorInvoiceExpenseDiscountsAndModifiedDelivery_encodeParseAndPrintAccurately() {
        val discounts = listOf(
            RotatorInvoiceExpenseDiscount(id = "d1", category = RotatorExpenseDiscountCategory.FOOD, amount = 120.0, detail = "Almuerzo"),
            RotatorInvoiceExpenseDiscount(id = "d2", category = RotatorExpenseDiscountCategory.TRANSPORT, amount = 60.0, detail = "Taxi"),
            RotatorInvoiceExpenseDiscount(id = "d3", category = RotatorExpenseDiscountCategory.RECHARGE, amount = 50.0, detail = "Saldo Tigo"),
            RotatorInvoiceExpenseDiscount(id = "d4", category = RotatorExpenseDiscountCategory.OTHER, amount = 20.0, detail = "Agua")
        )
        val csv = RotatorCashCollectionEntity.encodeExpenseDiscounts(discounts)
        val parsed = RotatorCashCollectionEntity.parseExpenseDiscounts(csv)

        assertEquals(4, parsed.size)
        assertEquals(RotatorExpenseDiscountCategory.FOOD, parsed[0].category)
        assertEquals(120.0, parsed[0].amount, 0.01)
        assertEquals("Almuerzo", parsed[0].detail)
        assertEquals(RotatorExpenseDiscountCategory.TRANSPORT, parsed[1].category)
        assertEquals(RotatorExpenseDiscountCategory.RECHARGE, parsed[2].category)
        assertEquals(RotatorExpenseDiscountCategory.OTHER, parsed[3].category)

        // Invoice with sales=2000, prizes=0, commission 10% (-200) -> base=1800,
        // discounts=-250 -> calculated=1550, modified delivery=1500
        val record = RotatorCashCollectionEntity(
            id = "crot-disc-1",
            collectionFolio = "CROT-20260510-JUAN-0009",
            tenantId = tenantId,
            adminId = "admin-1",
            adminName = "Carlos Admin",
            rotatorId = "rot-1",
            rotatorName = "Juan Rotador",
            totalSales = 2000.0,
            totalPrizesPaid = 0.0,
            rotatorCompensationType = CompensationType.PERCENTAGE.name,
            commissionPct = 10.0,
            commissionDeductionAmount = 200.0,
            baseNetBeforeRotatorDiscounts = 1800.0,
            rotatorExpenseDiscountsCsv = csv,
            rotatorExpenseDiscountTotal = 250.0,
            rotatorModifiedDeliveryAmount = 1500.0,
            rotatorDeliveryModificationNote = "Faltante C$50 pendiente mañana",
            netCollectedAmount = 1500.0,
            adminCashInflowAmount = 1500.0,
            collectionStatus = RotatorCollectionStatus.PAYMENT_SENT_PENDING_CONFIRM.name,
            createdAt = dateMillis(2026, Calendar.MAY, 10, 18, 0)
        )

        val lines = RotatorCollectionEngine.buildPrintableDeliveryReportLines(record, tz)
        assertTrue(lines.any { it.contains("Comisión") && it.contains("200.00") })
        assertTrue(lines.any { it.contains("Comida") && it.contains("120.00") })
        assertTrue(lines.any { it.contains("Transporte") && it.contains("60.00") })
        assertTrue(lines.any { it.contains("Recarga") && it.contains("50.00") })
        assertTrue(lines.any { it.contains("Otros") && it.contains("20.00") })
        assertTrue(lines.any { it.contains("Entrega Modif.") && it.contains("1500.00") })
        assertTrue(lines.any { it.contains("Faltante C$50") })
    }

    @Test
    fun deletedRotatorInvoiceAudit_buildsCompleteAuditReportAndWorkspaceDisplaysDeletedHistory() {
        val admin = sampleAdmin()
        val rotator = sampleRotator()
        val booth = sampleBooth()
        val draws = sampleDraws()
        val nowMs = dateMillis(2026, Calendar.MAY, 10, 19, 0)

        val deletedAudit = DeletedRotatorCashCollectionEntity(
            id = "del-crot-1",
            auditFolio = "AUD-CROT-DEL-001",
            originalCollectionId = "crot-1",
            originalCollectionFolio = "CROT-20260510-JUAN-0001",
            tenantId = tenantId,
            adminId = admin.id,
            adminName = admin.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            rotatorUsername = rotator.username,
            boothNamesSummary = booth.name,
            includedDrawsCount = 1,
            totalSales = 1000.0,
            totalPrizesPaid = 200.0,
            commissionPct = 10.0,
            commissionDeductionAmount = 100.0,
            rotatorExpenseDiscountTotal = 50.0,
            netCollectedAmount = 650.0,
            previousStatus = RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT.name,
            deletedByUserId = admin.id,
            deletedByName = admin.fullName,
            deletedByRole = UserRole.ADMINISTRATOR.name,
            deletionReason = "Corrección de comisiones",
            originalCreatedAt = nowMs - 300_000L,
            deletedAt = nowMs
        )

        val ws = RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = rotator.id,
            actor = admin,
            tenantId = tenantId,
            users = listOf(admin, rotator),
            scopedBooths = listOf(booth),
            allBooths = listOf(booth),
            draws = draws,
            tickets = emptyList(),
            winningNumberSales = emptyList(),
            deletedTicketReports = emptyList(),
            assignments = emptyList(),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            pastCollections = emptyList(),
            deletedCollections = listOf(deletedAudit),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertEquals(1, ws.deletedCollections.size)
        assertEquals("AUD-CROT-DEL-001", ws.deletedCollections.first().auditFolio)

        val auditLines = RotatorCollectionEngine.buildPrintableDeletedRotatorInvoiceLines(deletedAudit, tz)
        assertTrue(auditLines.any { it.contains("AUD-CROT-DEL-001") })
        assertTrue(auditLines.any { it.contains("CROT-20260510-JUAN-0001") })
        assertTrue(auditLines.any { it.contains("Corrección de comisiones") })
        assertTrue(auditLines.any { it.contains("650.00") })
    }
}
