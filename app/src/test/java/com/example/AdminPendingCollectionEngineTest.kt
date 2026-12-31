package com.example

import com.example.data.local.*
import com.example.data.repository.AdminPendingCollectionEngine
import com.example.data.repository.CollectionInvoiceEngine
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AdminPendingCollectionEngineTest {

    @Test
    fun buildDashboard_computesFinishedUncollectedNetAndActiveDrawSalesIndependently() {
        val tz = TimeZone.getTimeZone("America/Managua")
        // Server clock: 2026-11-30 13:30 (11:00 draw is FINISHED; 15:00 & 21:00 draws are ACTIVE)
        val serverNowMillis = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 30, 13, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val finishedTicketTime = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 30, 10, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val activeTicketTime = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 30, 13, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val draw11Finished = DrawEntity(
            id = "d11",
            tenantId = "TENANT_INTERNAL",
            name = "Diaria 11 AM",
            cutoffTime = "11:00",
            colorHex = 0xFF006D77,
            payoutMultiplier = 70.0
        )
        val draw3Active = DrawEntity(
            id = "d3",
            tenantId = "TENANT_INTERNAL",
            name = "Diaria 3 PM",
            cutoffTime = "15:00",
            colorHex = 0xFF1D4ED8,
            payoutMultiplier = 70.0
        )
        val draw9Active = DrawEntity(
            id = "d9",
            tenantId = "TENANT_INTERNAL",
            name = "Diaria 9 PM",
            cutoffTime = "21:00",
            colorHex = 0xFF7C3AED,
            payoutMultiplier = 70.0
        )

        val boothA = BoothEntity(
            id = "bA",
            tenantId = "TENANT_INTERNAL",
            boothCode = "P-01",
            name = "Puesto Mercado",
            location = "Mercado",
            salesLimit = 10000.0,
            baselineSalesLimit = 10000.0,
            permittedDrawIdsCsv = "d11,d3,d9",
            adminId = "adm1",
            assignedSellerId = "s1"
        )
        val boothB = BoothEntity(
            id = "bB",
            tenantId = "TENANT_INTERNAL",
            boothCode = "P-02",
            name = "Puesto Parque",
            location = "Parque",
            salesLimit = 10000.0,
            baselineSalesLimit = 10000.0,
            permittedDrawIdsCsv = "d11,d3,d9",
            adminId = "adm1",
            assignedSellerId = "s2"
        )
        val boothC = BoothEntity(
            id = "bC",
            tenantId = "TENANT_INTERNAL",
            boothCode = "P-03",
            name = "Puesto Terminal",
            location = "Terminal",
            salesLimit = 10000.0,
            baselineSalesLimit = 10000.0,
            permittedDrawIdsCsv = "d11,d3,d9",
            adminId = "adm1",
            assignedSellerId = "s3"
        )
        val otherAdminBooth = BoothEntity(
            id = "bOther",
            tenantId = "TENANT_INTERNAL",
            boothCode = "P-99",
            name = "Otro Admin",
            location = "Norte",
            salesLimit = 10000.0,
            baselineSalesLimit = 10000.0,
            permittedDrawIdsCsv = "d11,d3,d9",
            adminId = "adm2",
            assignedSellerId = "s9"
        )

        val seller1 = UserEntity(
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
            assignedBoothId = "bA"
        )
        val seller2 = seller1.copy(id = "s2", fullName = "Luis Vendedor", username = "luis", assignedBoothId = "bB")
        val seller3 = seller1.copy(id = "s3", fullName = "Maria Vendedora", username = "maria", assignedBoothId = "bC")

        val persistedFinished = listOf(
            // Booth A: PENDING finished draw -> Sales 1000 - Prizes 200 = 800
            FinishedDrawRecordEntity(
                id = "d11_bA_s1_2026-11-30",
                tenantId = "TENANT_INTERNAL",
                drawId = "d11",
                drawName = "Diaria 11 AM",
                drawColorHex = 0xFF006D77,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "bA",
                boothName = "Puesto Mercado",
                adminId = "adm1",
                adminName = "Admin Uno",
                sellerId = "s1",
                sellerName = "Ana Vendedora",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-30",
                shiftDateMillis = finishedTicketTime,
                totalSold = 1000.0,
                playCount = 10,
                winningNumber = "14",
                equivalentPrize = 200.0,
                collectionStatus = "PENDING"
            ),
            // Booth A: already COLLECTED prior draw -> MUST BE EXCLUDED
            FinishedDrawRecordEntity(
                id = "d11_bA_s1_2026-11-29",
                tenantId = "TENANT_INTERNAL",
                drawId = "d11",
                drawName = "Diaria 11 AM",
                drawColorHex = 0xFF006D77,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "bA",
                boothName = "Puesto Mercado",
                adminId = "adm1",
                adminName = "Admin Uno",
                sellerId = "s1",
                sellerName = "Ana Vendedora",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-29",
                shiftDateMillis = finishedTicketTime - 86_400_000L,
                totalSold = 2000.0,
                playCount = 20,
                winningNumber = "08",
                equivalentPrize = 0.0,
                collectionStatus = "COLLECTED"
            ),
            // Booth B: PENDING finished draw -> Sales 1500 - Prizes 100 = 1400 (highest -> should sort first!)
            FinishedDrawRecordEntity(
                id = "d11_bB_s2_2026-11-30",
                tenantId = "TENANT_INTERNAL",
                drawId = "d11",
                drawName = "Diaria 11 AM",
                drawColorHex = 0xFF006D77,
                cutoffTime = "11:00",
                payoutMultiplier = 70.0,
                raffleName = "La Diaria",
                boothId = "bB",
                boothName = "Puesto Parque",
                adminId = "adm1",
                adminName = "Admin Uno",
                sellerId = "s2",
                sellerName = "Luis Vendedor",
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-11-30",
                shiftDateMillis = finishedTicketTime,
                totalSold = 1500.0,
                playCount = 12,
                winningNumber = "14",
                equivalentPrize = 100.0,
                collectionStatus = "PENDING"
            )
            // Booth C: NO pending finished draws -> MUST NOT appear in pending list (even if it has active sales)
        )

        fun mkTicket(
            id: String,
            drawId: String,
            boothId: String,
            boothCode: String,
            sellerId: String,
            amount: Double,
            createdAt: Long,
            isVoided: Boolean = false,
            qr: String = "QR-$id"
        ) = TicketSaleEntity(
            id = id,
            tenantId = "TENANT_INTERNAL",
            drawId = drawId,
            boothId = boothId,
            boothCode = boothCode,
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "25",
            amount = amount,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = qr,
            physicalPrinted = true,
            isVoided = isVoided,
            createdAt = createdAt
        )

        val tickets = listOf(
            // Active draw d3 sales across Admin's booths: 300 + 250 + 150 = 700
            mkTicket("t1", "d3", "bA", "P-01", "s1", 300.0, activeTicketTime),
            mkTicket("t2", "d3", "bB", "P-02", "s2", 250.0, activeTicketTime),
            mkTicket("t3", "d3", "bC", "P-03", "s3", 150.0, activeTicketTime),
            // Active draw d9 sale at Booth A: 120
            mkTicket("t4", "d9", "bA", "P-01", "s1", 120.0, activeTicketTime),
            // Voided active ticket -> MUST BE EXCLUDED
            mkTicket("t5", "d3", "bA", "P-01", "s1", 999.0, activeTicketTime, isVoided = true),
            // POS draft active ticket -> MUST BE EXCLUDED
            mkTicket("t6", "d3", "bA", "P-01", "s1", 888.0, activeTicketTime, qr = "DRAFT-POS-1"),
            // Other Admin's booth active ticket -> MUST BE EXCLUDED
            mkTicket("t7", "d3", "bOther", "P-99", "s9", 500.0, activeTicketTime)
        )

        val scopedBooths = listOf(boothA, boothB, boothC)
        val allBooths = scopedBooths + otherAdminBooth
        val draws = listOf(draw11Finished, draw3Active, draw9Active)
        val users = listOf(seller1, seller2, seller3)

        val overviews = scopedBooths.map { booth ->
            CollectionInvoiceEngine.buildBoothOverview(
                booth = booth,
                tenantId = "TENANT_INTERNAL",
                users = users,
                draws = draws,
                booths = allBooths,
                tickets = tickets,
                dailyRegistry = emptyList(),
                persistedFinishedRecords = persistedFinished,
                invoices = emptyList(),
                serverNowMillis = serverNowMillis,
                timeZone = tz
            )
        }

        val dashboard = AdminPendingCollectionEngine.buildDashboard(
            tenantId = "TENANT_INTERNAL",
            boothOverviews = overviews,
            draws = draws,
            tickets = tickets,
            dailyRegistry = emptyList(),
            serverNowMillis = serverNowMillis,
            timeZone = tz
        )

        // Finished uncollected totals: Booth A (1000 - 200 = 800) + Booth B (1500 - 100 = 1400) = 2200
        assertEquals(2, dashboard.boothsWithPendingCount)
        assertEquals(2, dashboard.totalFinishedDrawsCount)
        assertEquals(2500.0, dashboard.totalFinishedSales, 0.01)
        assertEquals(300.0, dashboard.totalFinishedPrizes, 0.01)
        assertEquals(2200.0, dashboard.totalFinishedToCollect, 0.01)

        // Ordered descending by totalToCollect: Booth B (1400) then Booth A (800); Booth C omitted
        assertEquals(2, dashboard.pendingBoothRows.size)
        assertEquals("Puesto Parque", dashboard.pendingBoothRows[0].boothName)
        assertEquals(1400.0, dashboard.pendingBoothRows[0].totalToCollect, 0.01)
        assertEquals("Finalizado", dashboard.pendingBoothRows[0].statusLabel)

        assertEquals("Puesto Mercado", dashboard.pendingBoothRows[1].boothName)
        assertEquals(800.0, dashboard.pendingBoothRows[1].totalToCollect, 0.01)
        assertEquals("Finalizado", dashboard.pendingBoothRows[1].statusLabel)
        assertEquals(420.0, dashboard.pendingBoothRows[1].activeDrawsSales, 0.01)

        // Active draws total sales: d3 (700) + d9 (120) = 820 (excludes voided, drafts, and other admin's booth)
        assertEquals(820.0, dashboard.totalActiveDrawsSales, 0.01)
        assertEquals(2, dashboard.activeDrawsWithSalesCount)
        assertEquals("Diaria 3 PM", dashboard.activeDrawsBreakdown[0].drawName)
        assertEquals(700.0, dashboard.activeDrawsBreakdown[0].totalSales, 0.01)
        assertEquals(3, dashboard.activeDrawsBreakdown[0].boothsSellingCount)
        assertEquals("Diaria 9 PM", dashboard.activeDrawsBreakdown[1].drawName)
        assertEquals(120.0, dashboard.activeDrawsBreakdown[1].totalSales, 0.01)
    }
}
