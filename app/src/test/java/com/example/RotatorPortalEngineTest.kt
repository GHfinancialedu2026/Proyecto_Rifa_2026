package com.example

import com.example.data.local.*
import com.example.data.repository.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RotatorPortalEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun epochOf(year: Int, monthZeroBased: Int, day: Int, hour: Int = 10, minute: Int = 0): Long {
        return Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private val rotatorUser = UserEntity(
        id = "rot-1",
        tenantId = "t-1",
        username = "rotador1",
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "000000",
        fullName = "Carlos Rotador",
        role = UserRole.ROTATOR.name,
        administratorId = "admin-1",
        compensationType = CompensationType.PERCENTAGE.name,
        commissionPct = 15.0
    )

    private val adminUser = UserEntity(
        id = "admin-1",
        tenantId = "t-1",
        username = "admin1",
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "000000",
        fullName = "Ana Administradora",
        role = UserRole.ADMINISTRATOR.name
    )

    private val boothA = BoothEntity(
        id = "booth-a",
        tenantId = "t-1",
        name = "Puesto Central",
        location = "Mercado Oriental",
        adminId = "admin-1",
        assignedSellerId = "seller-1",
        raffleName = "Rifa Central",
        salesLimit = 50000.0,
        baselineSalesLimit = 50000.0,
        permittedDrawIdsCsv = "draw-11,draw-15"
    )

    private val boothB = BoothEntity(
        id = "booth-b",
        tenantId = "t-1",
        name = "Puesto Norte",
        location = "Bello Horizonte",
        adminId = "admin-1",
        assignedSellerId = "seller-2",
        raffleName = "Rifa Norte",
        salesLimit = 50000.0,
        baselineSalesLimit = 50000.0,
        permittedDrawIdsCsv = "draw-11,draw-15"
    )

    private val drawMorning = DrawEntity(
        id = "draw-11",
        tenantId = "t-1",
        name = "Diaria 11 AM",
        colorHex = 0xFF1565C0,
        cutoffTime = "11:00",
        payoutMultiplier = 80.0
    )

    private val drawAfternoon = DrawEntity(
        id = "draw-15",
        tenantId = "t-1",
        name = "Diaria 3 PM",
        colorHex = 0xFF2E7D32,
        cutoffTime = "15:00",
        payoutMultiplier = 80.0
    )

    @Test
    fun evaluateRotatorPortalAccess_unlocksVentaOnlyWhenUnblockedBoothAssigned() {
        val nowMs = epochOf(2026, Calendar.DECEMBER, 10, 9, 30)
        val activeAssignment = RotatorBoothAssignmentEntity(
            id = "asg-1",
            tenantId = "t-1",
            adminId = "admin-1",
            adminName = "Ana Administradora",
            boothId = "booth-a",
            boothName = "Puesto Central",
            previousSellerId = "seller-1",
            previousSellerName = "Juan Vendedor",
            rotatorId = "rot-1",
            rotatorName = "Carlos Rotador",
            allDraws = false,
            targetDrawIdsCsv = "draw-11",
            targetDrawNames = "Diaria 11 AM",
            startDateKey = "2026-12-10",
            endDateKey = "2026-12-10",
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )

        // 1. Active assignment + no active seller session -> Venta UNLOCKED
        val unlocked = RotatorPortalEngine.evaluateRotatorPortalAccess(
            rotator = rotatorUser,
            tenantBooths = listOf(boothA),
            assignments = listOf(activeAssignment),
            draws = listOf(drawMorning),
            activeSellerBoothSessions = emptyMap(),
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertTrue(unlocked.canEnterSalesMode)
        assertEquals("booth-a", unlocked.primaryActiveBooth?.id)

        // 2. Active assignment + titular seller active -> Venta LOCKED with clear reason
        val lockedBySeller = RotatorPortalEngine.evaluateRotatorPortalAccess(
            rotator = rotatorUser,
            tenantBooths = listOf(boothA),
            assignments = listOf(activeAssignment),
            draws = listOf(drawMorning),
            activeSellerBoothSessions = mapOf("booth-a" to "seller-1"),
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertFalse(lockedBySeller.canEnterSalesMode)
        assertNull(lockedBySeller.primaryActiveBooth)
        assertTrue(lockedBySeller.salesUnavailableReason.contains("vendedor titular", ignoreCase = true))

        // 3. No active assignment -> Venta LOCKED
        val lockedNoBooth = RotatorPortalEngine.evaluateRotatorPortalAccess(
            rotator = rotatorUser,
            tenantBooths = listOf(boothA),
            assignments = emptyList(),
            draws = listOf(drawMorning),
            activeSellerBoothSessions = emptyMap(),
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertFalse(lockedNoBooth.canEnterSalesMode)
        assertTrue(lockedNoBooth.salesUnavailableReason.contains("Calendario", ignoreCase = true))
    }

    @Test
    fun buildRotatorEarningsReport_computesCommissionPerDrawAndFiltersCustomDateInterval() {
        val nowMs = epochOf(2026, Calendar.DECEMBER, 10, 14, 0)
        val tickets = listOf(
            TicketSaleEntity(
                id = "tk-1",
                ticketFolioUuid = "folio-1",
                tenantId = "t-1",
                drawId = "draw-11",
                boothId = "booth-a",
                boothName = "Puesto Central",
                sellerId = "rot-1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "12",
                amount = 1000.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "qr-1",
                physicalPrinted = true,
                createdAt = epochOf(2026, Calendar.DECEMBER, 5, 10, 0)
            ),
            TicketSaleEntity(
                id = "tk-2",
                ticketFolioUuid = "folio-2",
                tenantId = "t-1",
                drawId = "draw-15",
                boothId = "booth-b",
                boothName = "Puesto Norte",
                sellerId = "rot-1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = "44",
                amount = 2000.0,
                paymentMethod = PaymentMethod.CASH.name,
                qrCodeHash = "qr-2",
                physicalPrinted = true,
                createdAt = epochOf(2026, Calendar.DECEMBER, 10, 12, 0)
            )
        )

        // All time -> both draws, 15% of 3000 = 450
        val allReport = RotatorPortalEngine.buildRotatorEarningsReport(
            rotator = rotatorUser,
            tenantId = "t-1",
            tickets = tickets,
            winningNumberSales = emptyList(),
            booths = listOf(boothA, boothB),
            draws = listOf(drawMorning, drawAfternoon),
            assignments = emptyList(),
            nonWorkedShifts = emptyList(),
            preset = RotatorDateRangePreset.ALL_TIME,
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertEquals(2, allReport.totalDrawsCount)
        assertEquals(3000.0, allReport.totalSales, 0.01)
        assertEquals(450.0, allReport.totalEarnedAmount, 0.01)

        // Custom range strictly Dec 8..Dec 10 -> only Dec 10 draw (2000 * 15% = 300)
        val customReport = RotatorPortalEngine.buildRotatorEarningsReport(
            rotator = rotatorUser,
            tenantId = "t-1",
            tickets = tickets,
            winningNumberSales = emptyList(),
            booths = listOf(boothA, boothB),
            draws = listOf(drawMorning, drawAfternoon),
            assignments = emptyList(),
            nonWorkedShifts = emptyList(),
            preset = RotatorDateRangePreset.CUSTOM,
            customStartDateKey = "2026-12-08",
            customEndDateKey = "2026-12-10",
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertEquals(1, customReport.totalDrawsCount)
        assertEquals(2000.0, customReport.totalSales, 0.01)
        assertEquals(300.0, customReport.totalEarnedAmount, 0.01)
        assertEquals("Puesto Norte", customReport.rows.first().boothName)
    }

    @Test
    fun buildRotatorCalendarMonth_highlightsMultiDaySpanAndClassifiesStatuses() {
        val nowMs = epochOf(2026, Calendar.DECEMBER, 10, 9, 0)
        val todayAssignment = RotatorBoothAssignmentEntity(
            id = "asg-today",
            tenantId = "t-1",
            adminId = "admin-1",
            adminName = "Ana Administradora",
            boothId = "booth-a",
            boothName = "Puesto Central",
            previousSellerId = "seller-1",
            previousSellerName = "Juan Vendedor",
            rotatorId = "rot-1",
            rotatorName = "Carlos Rotador",
            allDraws = false,
            targetDrawIdsCsv = "draw-11,draw-15",
            targetDrawNames = "Diaria 11 AM, Diaria 3 PM",
            startDateKey = "2026-12-10",
            endDateKey = "2026-12-12",
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )
        val upcomingAssignment = RotatorBoothAssignmentEntity(
            id = "asg-future",
            tenantId = "t-1",
            adminId = "admin-1",
            adminName = "Ana Administradora",
            boothId = "booth-b",
            boothName = "Puesto Norte",
            previousSellerId = "seller-2",
            previousSellerName = "Maria Vendedora",
            rotatorId = "rot-1",
            rotatorName = "Carlos Rotador",
            allDraws = true,
            targetDrawIdsCsv = "",
            targetDrawNames = "Todos los sorteos",
            startDateKey = "2026-12-18",
            endDateKey = "2026-12-19",
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )

        val cal = RotatorPortalEngine.buildRotatorCalendarMonth(
            rotatorId = "rot-1",
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            assignments = listOf(todayAssignment, upcomingAssignment),
            booths = listOf(boothA, boothB),
            draws = listOf(drawMorning, drawAfternoon),
            users = listOf(adminUser, rotatorUser),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertEquals("Diciembre 2026", cal.monthTitleEs)
        assertEquals(1, cal.activeTodayCount)
        assertEquals(1, cal.upcomingCount)
        assertEquals(0, cal.dayCells.size % 7)

        val dec10 = cal.dayCells.firstOrNull { it.dateKey == "2026-12-10" }
        val dec11 = cal.dayCells.firstOrNull { it.dateKey == "2026-12-11" }
        val dec18 = cal.dayCells.firstOrNull { it.dateKey == "2026-12-18" }
        val dec20 = cal.dayCells.firstOrNull { it.dateKey == "2026-12-20" }

        assertNotNull(dec10)
        assertTrue(dec10!!.isToday)
        assertTrue(dec10.hasActiveNow)
        assertTrue(dec11!!.hasAssignments)
        assertTrue(dec18!!.hasUpcoming)
        assertFalse(dec20!!.hasAssignments)
    }

    @Test
    fun rotatorWorkspace_resolvesAssignedAdminAndSeparatesPendingVsPaidInvoices() {
        val nowMs = epochOf(2026, Calendar.DECEMBER, 10, 14, 0)
        val pendingInvoice = RotatorCashCollectionEntity(
            id = "col-pending",
            collectionFolio = "CROT-20261210-CARL-0001",
            tenantId = "t-1",
            adminId = "admin-1",
            adminName = "Ana Administradora",
            rotatorId = "rot-1",
            rotatorName = "Carlos Rotador",
            totalSales = 1500.0,
            netCollectedAmount = 1500.0,
            collectedSaleFoliosCsv = "folio-1",
            collectionStatus = RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT.name,
            createdAt = nowMs - 1000L
        )
        val paidInvoice = RotatorCashCollectionEntity(
            id = "col-paid",
            collectionFolio = "CROT-20261209-CARL-0002",
            tenantId = "t-1",
            adminId = "admin-1",
            adminName = "Ana Administradora",
            rotatorId = "rot-1",
            rotatorName = "Carlos Rotador",
            totalSales = 2500.0,
            netCollectedAmount = 2500.0,
            collectedSaleFoliosCsv = "folio-0",
            collectionStatus = RotatorCollectionStatus.PAID.name,
            createdAt = nowMs - 86_400_000L
        )

        val ws = RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = "rot-1",
            actor = rotatorUser,
            tenantId = "t-1",
            users = listOf(adminUser, rotatorUser),
            scopedBooths = listOf(boothA),
            allBooths = listOf(boothA),
            draws = listOf(drawMorning),
            tickets = emptyList(),
            winningNumberSales = emptyList(),
            deletedTicketReports = emptyList(),
            assignments = emptyList(),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            pastCollections = listOf(pendingInvoice, paidInvoice),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertEquals("admin-1", ws.adminId)
        assertEquals("Ana Administradora", ws.adminName)
        assertEquals(1, ws.awaitingRotatorPaymentInvoices.size)
        assertEquals(1, ws.paidInvoices.size)
        assertEquals(1500.0, ws.totalPendingInvoicesAmount, 0.01)
        assertEquals(2500.0, ws.totalPaidInvoicesAmount, 0.01)
        assertEquals(2500.0, ws.totalHistoricalCollectedNet, 0.01)
    }
}
