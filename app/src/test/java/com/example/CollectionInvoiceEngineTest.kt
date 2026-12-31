package com.example

import com.example.data.local.*
import com.example.data.repository.BoothCollectionOverview
import com.example.data.repository.CollectionInvoiceEngine
import org.junit.Assert.*
import org.junit.Test

class CollectionInvoiceEngineTest {

    @Test
    fun sellerCommissionDeduction_appliesOnlyToPercentageRegime() {
        val pctDeduction = CollectionInvoiceEngine.computeSellerCommissionDeduction(
            totalSales = 1500.0,
            compensationType = CompensationType.PERCENTAGE,
            commissionPct = 10.0
        )
        val fixedDeduction = CollectionInvoiceEngine.computeSellerCommissionDeduction(
            totalSales = 1500.0,
            compensationType = CompensationType.FIXED,
            commissionPct = 10.0
        )
        assertEquals(150.0, pctDeduction, 0.01)
        assertEquals(0.0, fixedDeduction, 0.01)
    }

    @Test
    fun positiveInvoiceWithSellerRentDiscount_deductsCommissionAndRentAndRecordsAdminInflow() {
        val calc = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 1000.0,
            totalPrizes = 200.0,
            sellerCommissionAmount = 100.0,
            adminNegativeCoverAmount = 0.0,
            sellerDiscountAmount = 150.0
        )
        assertEquals(700.0, calc.rawBalanceAfterCommission, 0.01)
        assertEquals(550.0, calc.finalPayableAmount, 0.01)
        assertEquals(550.0, calc.adminCashInflowAmount, 0.01)
        assertEquals(0.0, calc.adminCashOutflowAmount, 0.01)
        assertEquals(InvoiceCashDirection.INFLOW, calc.cashDirection)
    }

    @Test
    fun negativeBalanceInvoice_preservesCommissionZeroesInvoiceAndRecordsAdminOutflow() {
        // Sales 500 - Prizes 800 - Commission 50 = -350 -> Admin covers 350 -> Invoice closes at C$ 0.00
        val calc = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 500.0,
            totalPrizes = 800.0,
            sellerCommissionAmount = 50.0,
            adminNegativeCoverAmount = 350.0,
            sellerDiscountAmount = 0.0
        )
        assertEquals(-350.0, calc.rawBalanceAfterCommission, 0.01)
        assertEquals(50.0, calc.sellerCommissionAmount, 0.01)
        assertEquals(0.0, calc.finalPayableAmount, 0.01)
        assertEquals(0.0, calc.adminCashInflowAmount, 0.01)
        assertEquals(350.0, calc.adminCashOutflowAmount, 0.01)
        assertEquals(InvoiceCashDirection.OUTFLOW, calc.cashDirection)
    }

    @Test
    fun negativeBalanceInvoice_locksAdminCoverStrictlyToExactNegativeAmount() {
        // Sales 500 - Prizes 800 - Commission 50 = -350
        // Even if caller passes less (100) or more (500), Admin must disburse exact 350.0
        val lowerAttempt = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 500.0,
            totalPrizes = 800.0,
            sellerCommissionAmount = 50.0,
            adminNegativeCoverAmount = 100.0,
            sellerDiscountAmount = 0.0
        )
        assertEquals(350.0, lowerAttempt.adminNegativeCoverAmount, 0.01)
        assertEquals(350.0, lowerAttempt.adminCashOutflowAmount, 0.01)
        assertEquals(0.0, lowerAttempt.finalPayableAmount, 0.01)

        val higherAttempt = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 500.0,
            totalPrizes = 800.0,
            sellerCommissionAmount = 50.0,
            adminNegativeCoverAmount = 500.0,
            sellerDiscountAmount = 25.0
        )
        assertEquals(350.0, higherAttempt.adminNegativeCoverAmount, 0.01)
        assertEquals(375.0, higherAttempt.adminCashOutflowAmount, 0.01)
        assertEquals(0.0, higherAttempt.finalPayableAmount, 0.01)
    }

    @Test
    fun adminCajaAccounting_computesInflowsOutflowsNetPendingDeliveryAndDeliveredTotals() {
        val inflowInvoice = CollectionInvoiceEntity(
            id = "inv-1",
            invoiceFolio = "FAC-001",
            tenantId = "TENANT_INTERNAL",
            adminId = "admin-1",
            adminName = "Admin Uno",
            boothId = "b-1",
            boothName = "Puesto 1",
            sellerId = "s-1",
            sellerName = "Vendedor 1",
            totalSales = 1000.0,
            totalPrizes = 100.0,
            sellerCommissionAmount = 100.0,
            sellerDiscountAmount = 50.0,
            sellerDiscountDetail = "Pago de Alquiler",
            finalPayableAmount = 750.0,
            adminCashInflowAmount = 750.0,
            adminCashOutflowAmount = 0.0,
            cashDirection = InvoiceCashDirection.INFLOW.name,
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name
        )
        val outflowInvoice = CollectionInvoiceEntity(
            id = "inv-2",
            invoiceFolio = "FAC-002",
            tenantId = "TENANT_INTERNAL",
            adminId = "admin-1",
            adminName = "Admin Uno",
            boothId = "b-2",
            boothName = "Puesto 2",
            sellerId = "s-2",
            sellerName = "Vendedor 2",
            totalSales = 400.0,
            totalPrizes = 600.0,
            sellerCommissionAmount = 40.0,
            rawBalanceAfterCommission = -240.0,
            isNegativeBalance = true,
            adminNegativeCoverAmount = 240.0,
            finalPayableAmount = 0.0,
            adminCashInflowAmount = 0.0,
            adminCashOutflowAmount = 240.0,
            cashDirection = InvoiceCashDirection.OUTFLOW.name,
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name
        )
        val deliveredInvoice = CollectionInvoiceEntity(
            id = "inv-3",
            invoiceFolio = "FAC-003",
            tenantId = "TENANT_INTERNAL",
            adminId = "admin-1",
            adminName = "Admin Uno",
            boothId = "b-1",
            boothName = "Puesto 1",
            sellerId = "s-1",
            sellerName = "Vendedor 1",
            totalSales = 500.0,
            totalPrizes = 0.0,
            sellerCommissionAmount = 50.0,
            finalPayableAmount = 450.0,
            adminCashInflowAmount = 450.0,
            adminCashOutflowAmount = 0.0,
            cashDirection = InvoiceCashDirection.INFLOW.name,
            status = CollectionInvoiceStatus.DELIVERED_TO_TREASURY.name
        )

        val summary = CollectionInvoiceEngine.computeAdminCajaAccounting(
            listOf(inflowInvoice, outflowInvoice, deliveredInvoice)
        )

        assertEquals(2, summary.pendingDeliveryInvoices.size)
        assertEquals(1, summary.deliveredInvoices.size)
        assertEquals(750.0, summary.pendingDeliveryCashInflow, 0.01)
        assertEquals(240.0, summary.pendingDeliveryCashOutflow, 0.01)
        assertEquals(510.0, summary.pendingDeliveryNetCash, 0.01)
        assertEquals(140.0, summary.pendingDeliveryCommissionsTotal, 0.01)
        assertEquals(50.0, summary.pendingDeliverySellerDiscountsTotal, 0.01)
        assertEquals(450.0, summary.deliveredNetCash, 0.01)
    }

    @Test
    fun statusLabels_matchExactSellerAdminAndTreasuryLifecycle() {
        assertEquals("Pendiente de Cobro", CollectionInvoiceStatus.PENDING_COLLECTION.labelForRole(UserRole.ADMINISTRATOR))
        assertEquals("Enviado el Pago", CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM.labelForRole(UserRole.ADMINISTRATOR))
        assertEquals("Pendiente por Confirmar", CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM.labelForRole(UserRole.SELLER))
        assertEquals("Pago Recibido", CollectionInvoiceStatus.PAYMENT_RECEIVED.labelForRole(UserRole.ADMINISTRATOR))
        assertEquals("Pago Recibido", CollectionInvoiceStatus.PAYMENT_RECEIVED.labelForRole(UserRole.SELLER))
        assertEquals("Facturas Entregadas", CollectionInvoiceStatus.DELIVERED_TO_TREASURY.labelForRole(UserRole.ADMINISTRATOR))
        assertEquals("Pago Recibido", CollectionInvoiceStatus.DELIVERED_TO_TREASURY.labelForRole(UserRole.SELLER))
    }

    @Test
    fun buildBoothOverview_includesAllPendingDrawsForSellerAndRotatorAndExcludesCollectedShifts() {
        val tz = java.util.TimeZone.getTimeZone("America/Managua")
        val booth = BoothEntity(
            id = "b1",
            tenantId = "TENANT_INTERNAL",
            boothCode = "P-01",
            name = "Puesto Central",
            location = "Centro",
            salesLimit = 10000.0,
            baselineSalesLimit = 10000.0,
            permittedDrawIdsCsv = "d11,d3,d9",
            adminId = "adm1",
            assignedSellerId = "s1"
        )
        val seller = UserEntity(
            id = "s1",
            tenantId = "TENANT_INTERNAL",
            fullName = "Ana Vendedora",
            username = "ana",
            passwordHash = "h",
            passwordSalt = "s",
            role = UserRole.SELLER.name,
            twoFactorCode = "123456",
            compensationType = CompensationType.PERCENTAGE.name,
            commissionPct = 10.0,
            assignedBoothId = "b1"
        )
        val rotator = UserEntity(
            id = "r1",
            tenantId = "TENANT_INTERNAL",
            fullName = "Carlos Rotador",
            username = "carlos",
            passwordHash = "h",
            passwordSalt = "s",
            role = UserRole.ROTATOR.name,
            twoFactorCode = "123456"
        )
        val draw11 = DrawEntity(
            id = "d11",
            tenantId = "TENANT_INTERNAL",
            name = "Diaria 11 AM",
            cutoffTime = "11:00",
            colorHex = 0xFF006D77,
            payoutMultiplier = 70.0
        )
        val draw3 = DrawEntity(
            id = "d3",
            tenantId = "TENANT_INTERNAL",
            name = "Diaria 3 PM",
            cutoffTime = "15:00",
            colorHex = 0xFF006D77,
            payoutMultiplier = 70.0
        )
        val draw9 = DrawEntity(
            id = "d9",
            tenantId = "TENANT_INTERNAL",
            name = "Diaria 9 PM",
            cutoffTime = "21:00",
            colorHex = 0xFF006D77,
            payoutMultiplier = 70.0
        )

        fun mkRecord(
            id: String,
            drawId: String,
            drawName: String,
            cutoffTime: String,
            sellerId: String,
            sellerName: String,
            sellerRole: String,
            dayKey: String,
            dateMs: Long,
            sold: Double,
            winNum: String,
            prize: Double,
            status: String
        ) = FinishedDrawRecordEntity(
            id = id,
            tenantId = "TENANT_INTERNAL",
            drawId = drawId,
            drawName = drawName,
            drawColorHex = 0xFF006D77,
            cutoffTime = cutoffTime,
            payoutMultiplier = 70.0,
            raffleName = "La Diaria",
            boothId = "b1",
            boothName = "Puesto Central",
            adminId = "adm1",
            adminName = "Admin Uno",
            sellerId = sellerId,
            sellerName = sellerName,
            sellerRole = sellerRole,
            shiftDayKey = dayKey,
            shiftDateMillis = dateMs,
            totalSold = sold,
            playCount = 5,
            winningNumber = winNum,
            equivalentPrize = prize,
            collectionStatus = status
        )

        val persisted = listOf(
            // 1) Already COLLECTED draw by Seller -> MUST BE EXCLUDED
            mkRecord("d11_b1_s1_2026-11-28", "d11", "Diaria 11 AM", "11:00", "s1", "Ana Vendedora", UserRole.SELLER.name, "2026-11-28", 1_764_349_200_000L, 500.0, "12", 0.0, "COLLECTED"),
            // 2) PENDING draw sold ONLY by Rotator -> MUST BE INCLUDED
            mkRecord("d3_b1_r1_2026-11-29", "d3", "Diaria 3 PM", "15:00", "r1", "Carlos Rotador", UserRole.ROTATOR.name, "2026-11-29", 1_764_450_000_000L, 300.0, "05", 70.0, "PENDING"),
            // 3) PENDING draw where BOTH Seller AND Rotator sold -> MUST CONSOLIDATE into 1 PENDING draw
            mkRecord("d9_b1_s1_2026-11-29", "d9", "Diaria 9 PM", "21:00", "s1", "Ana Vendedora", UserRole.SELLER.name, "2026-11-29", 1_764_471_600_000L, 400.0, "19", 0.0, "PENDING"),
            mkRecord("d9_b1_r1_2026-11-29", "d9", "Diaria 9 PM", "21:00", "r1", "Carlos Rotador", UserRole.ROTATOR.name, "2026-11-29", 1_764_471_700_000L, 200.0, "19", 140.0, "PENDING"),
            // 4) Mixed date/draw where Seller was ALREADY COLLECTED (1000) and Rotator is still PENDING (100)
            //    -> ONLY Rotator's PENDING 100 must be included (Seller's 1000 must NOT be double-billed)
            mkRecord("d11_b1_s1_2026-11-29", "d11", "Diaria 11 AM", "11:00", "s1", "Ana Vendedora", UserRole.SELLER.name, "2026-11-29", 1_764_435_600_000L, 1000.0, "33", 0.0, "COLLECTED"),
            mkRecord("d11_b1_r1_2026-11-29", "d11", "Diaria 11 AM", "11:00", "r1", "Carlos Rotador", UserRole.ROTATOR.name, "2026-11-29", 1_764_435_700_000L, 100.0, "33", 0.0, "PENDING")
        )

        val overview = CollectionInvoiceEngine.buildBoothOverview(
            booth = booth,
            tenantId = "TENANT_INTERNAL",
            users = listOf(seller, rotator),
            draws = listOf(draw11, draw3, draw9),
            booths = listOf(booth),
            tickets = emptyList(),
            dailyRegistry = emptyList(),
            persistedFinishedRecords = persisted,
            invoices = emptyList(),
            serverNowMillis = 1_764_520_000_000L,
            timeZone = tz
        )

        // Exactly 3 pending draws: d3 (Rotator 300), d9 (Seller 400 + Rotator 200 = 600), d11 (Rotator pending 100)
        assertEquals(3, overview.pendingDrawsCount)
        assertEquals(1000.0, overview.totalPendingSales, 0.01)
        assertEquals(210.0, overview.totalPendingPrizes, 0.01)
        // Commission seller earns 10% ONLY on own sales (400 -> 40), omitting rotator sales (600)
        assertEquals(400.0, overview.sellerOwnPendingSales, 0.01)
        assertEquals(600.0, overview.rotatorNetMovementAmount, 0.01)
        assertEquals(40.0, overview.sellerCommissionAmount, 0.01)

        // Verify encoded draw details preserve Seller & Rotator operator provenance
        val parsedDetails = CollectionInvoiceEngine.parseDrawDetails(
            CollectionInvoiceEngine.encodeDrawDetails(overview.pendingDraws)
        )
        assertEquals(3, parsedDetails.size)
        val combinedDraw = parsedDetails.first { it.drawName == "Diaria 9 PM" }
        assertTrue(combinedDraw.operatorsLabel.contains("Ana Vendedora (Vendedor)"))
        assertTrue(combinedDraw.operatorsLabel.contains("Carlos Rotador (Rotador)"))
    }

    @Test
    fun reclaimedPendingPrizes_addedToInvoiceIncreasesPayableAndOffsetsNegativeDraws() {
        // Positive draw balance (1000 - 200 - 100 = 700) + Reclaimed unpaid prize (350) = 1050
        val positiveCalc = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 1000.0,
            totalPrizes = 200.0,
            sellerCommissionAmount = 100.0,
            adminNegativeCoverAmount = 0.0,
            sellerDiscountAmount = 0.0,
            reclaimedPendingPrizesAmount = 350.0
        )
        assertEquals(350.0, positiveCalc.reclaimedPendingPrizesAmount, 0.01)
        assertEquals(1050.0, positiveCalc.rawBalanceAfterCommission, 0.01)
        assertEquals(1050.0, positiveCalc.finalPayableAmount, 0.01)
        assertEquals(InvoiceCashDirection.INFLOW, positiveCalc.cashDirection)

        // Negative draw balance (300 - 500 - 30 = -230) + Reclaimed unpaid prize (400) = +170
        val offsetCalc = CollectionInvoiceEngine.calculateSettlement(
            totalSales = 300.0,
            totalPrizes = 500.0,
            sellerCommissionAmount = 30.0,
            adminNegativeCoverAmount = 0.0,
            sellerDiscountAmount = 0.0,
            reclaimedPendingPrizesAmount = 400.0
        )
        assertEquals(170.0, offsetCalc.rawBalanceAfterCommission, 0.01)
        assertEquals(170.0, offsetCalc.finalPayableAmount, 0.01)
        assertEquals(170.0, offsetCalc.adminCashInflowAmount, 0.01)
        assertEquals(0.0, offsetCalc.adminCashOutflowAmount, 0.01)
    }

    @Test
    fun reclaimedPendingPrizes_custodyStatusFlagsAndAdminAccountingTotals() {
        assertTrue(ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT.sellerLacksCash)
        assertTrue(ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN.sellerLacksCash)
        assertTrue(ReclaimedPrizeCustodyStatus.HELD_BY_CAJA.sellerLacksCash)
        assertTrue(ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA.sellerLacksCash)
        assertTrue(ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC.sellerLacksCash)
        assertFalse(ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER.sellerLacksCash)
        assertFalse(ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT.sellerLacksCash)

        assertTrue(ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN.eligibleForSellerDiscountAfterPayout)
        assertTrue(ReclaimedPrizeCustodyStatus.HELD_BY_CAJA.eligibleForSellerDiscountAfterPayout)
        assertTrue(ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA.eligibleForSellerDiscountAfterPayout)
        assertFalse(ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER.eligibleForSellerDiscountAfterPayout)
        assertFalse(ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT.eligibleForSellerDiscountAfterPayout)

        val invPendingDelivery = CollectionInvoiceEntity(
            id = "inv-rec-1",
            invoiceFolio = "FAC-REC-1",
            tenantId = "TENANT_INTERNAL",
            adminId = "admin-1",
            adminName = "Admin Uno",
            boothId = "b-1",
            boothName = "Puesto 1",
            sellerId = "s-1",
            sellerName = "Vendedor 1",
            totalSales = 500.0,
            totalPrizes = 0.0,
            reclaimedPendingPrizesAmount = 700.0,
            reclaimedPendingPrizesCount = 1,
            reclaimedPendingPrizeFoliosCsv = "TKT-001 (#24)",
            finalPayableAmount = 1200.0,
            adminCashInflowAmount = 1200.0,
            cashDirection = InvoiceCashDirection.INFLOW.name,
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name
        )
        val invDelivered = invPendingDelivery.copy(
            id = "inv-rec-2",
            invoiceFolio = "FAC-REC-2",
            reclaimedPendingPrizesAmount = 350.0,
            finalPayableAmount = 850.0,
            adminCashInflowAmount = 850.0,
            status = CollectionInvoiceStatus.DELIVERED_TO_TREASURY.name
        )
        val summary = CollectionInvoiceEngine.computeAdminCajaAccounting(listOf(invPendingDelivery, invDelivered))
        assertEquals(700.0, summary.pendingDeliveryReclaimedPrizesTotal, 0.01)
        assertEquals(350.0, summary.deliveredReclaimedPrizesTotal, 0.01)
    }

    @Test
    fun computeAdminPendingCollectionsSummary_aggregatesPendingDrawsAndNetToCollect() {
        val booth1 = BoothEntity(
            id = "b1",
            boothCode = "PST-0001",
            tenantId = "TENANT_INTERNAL",
            adminId = "adm1",
            name = "Puesto Comisión",
            location = "Centro",
            assignedSellerId = "s1",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = "d1"
        )
        val booth2 = booth1.copy(id = "b2", boothCode = "PST-0002", name = "Puesto Fijo", assignedSellerId = "s2")
        val ov1 = BoothCollectionOverview(
            booth = booth1,
            assignedSeller = null,
            sellerDisplayName = "Ana",
            sellerCompensationType = CompensationType.PERCENTAGE,
            sellerCommissionPct = 10.0,
            lastCollectedDrawDate = "—",
            lastCollectedDrawName = "—",
            pendingDraws = emptyList(),
            pendingDrawsCount = 3,
            totalPendingSales = 1000.0,
            totalPendingPrizes = 210.0,
            sellerCommissionAmount = 100.0,
            rawBalanceAfterCommission = 690.0,
            isNegativeBalance = false,
            requiredNegativeCoverAmount = 0.0,
            activeOpenInvoice = null,
            boothInvoices = emptyList()
        )
        val ov2 = BoothCollectionOverview(
            booth = booth2,
            assignedSeller = null,
            sellerDisplayName = "Luis",
            sellerCompensationType = CompensationType.FIXED,
            sellerCommissionPct = 0.0,
            lastCollectedDrawDate = "—",
            lastCollectedDrawName = "—",
            pendingDraws = emptyList(),
            pendingDrawsCount = 2,
            totalPendingSales = 600.0,
            totalPendingPrizes = 140.0,
            sellerCommissionAmount = 0.0,
            rawBalanceAfterCommission = 460.0,
            isNegativeBalance = false,
            requiredNegativeCoverAmount = 0.0,
            activeOpenInvoice = null,
            boothInvoices = emptyList()
        )

        val agg = CollectionInvoiceEngine.computeAdminPendingCollectionsSummary(listOf(ov1, ov2))
        assertEquals(2, agg.boothsWithPendingDrawsCount)
        assertEquals(5, agg.totalPendingDrawsCount)
        assertEquals(1600.0, agg.totalPendingSales, 0.01)
        assertEquals(350.0, agg.totalPendingPrizes, 0.01)
        assertEquals(100.0, agg.totalPendingSellerCommission, 0.01)
        // venta (1600) - premios (350) - comisión pago vendedor (100) = 1150.0
        assertEquals(1150.0, agg.totalToCollectNet, 0.01)
    }
}


