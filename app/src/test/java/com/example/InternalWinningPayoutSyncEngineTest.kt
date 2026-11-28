package com.example

import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.InternalWinningPayoutSyncEngine
import com.example.security.SecurityConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class InternalWinningPayoutSyncEngineTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun epochUtc(year: Int, monthZeroBased: Int, day: Int, hour: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(year, monthZeroBased, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleUser(id: String, role: UserRole, external: Boolean = false) = UserEntity(
        id = id,
        tenantId = if (external) "TENANT_EXT_1" else SecurityConstants.TENANT_INTERNAL,
        username = id,
        fullName = "User $id",
        role = role.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "123456",
        isExternalRental = external
    )

    private fun sampleBooth(id: String, code: String, sellerId: String, external: Boolean = false) = BoothEntity(
        id = id,
        boothCode = code,
        tenantId = if (external) "TENANT_EXT_1" else SecurityConstants.TENANT_INTERNAL,
        adminId = "admin1",
        name = "Puesto $code",
        location = "Centro",
        assignedSellerId = sellerId,
        salesLimit = 500.0,
        baselineSalesLimit = 500.0,
        permittedDrawIdsCsv = "draw_am",
        isExternalRental = external
    )

    private fun sampleTicket(
        id: String,
        folio: String,
        drawId: String,
        boothId: String,
        sellerId: String,
        number: String,
        amount: Double,
        createdAt: Long,
        tenantId: String = SecurityConstants.TENANT_INTERNAL,
        isVoided: Boolean = false
    ) = TicketSaleEntity(
        id = id,
        ticketFolioUuid = folio,
        tenantId = tenantId,
        drawId = drawId,
        boothId = boothId,
        sellerId = sellerId,
        customerNameEnc = "",
        customerPhoneEnc = "",
        number = number,
        amount = amount,
        paymentMethod = PaymentMethod.CASH.name,
        qrCodeHash = "QR-$id",
        physicalPrinted = true,
        isVoided = isVoided,
        createdAt = createdAt
    )

    @Test
    fun assignAndModifyWinningNumber_updatesOnlyMatchingInternalSalesAndBuildsExecutiveSummary() {
        val owner = sampleUser("owner1", UserRole.OWNER)
        val s1 = sampleUser("s1", UserRole.SELLER)
        val s2 = sampleUser("s2", UserRole.ROTATOR)
        val extSeller = sampleUser("s_ext", UserRole.SELLER, external = true)

        val b1 = sampleBooth("b1", "PST-001", "s1")
        val b2 = sampleBooth("b2", "PST-002", "s2")
        val b3 = sampleBooth("b3", "PST-003", "s1") // Internal booth that did NOT sell the winning number
        val bExt = sampleBooth("b_ext", "PST-EXT", "s_ext", external = true)

        val drawAm = DrawEntity(
            id = "draw_am",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Mañana",
            colorHex = 0xFF00897B,
            cutoffTime = "11:00",
            payoutMultiplier = 80.0
        )
        val drawPm = DrawEntity(
            id = "draw_pm",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Tarde",
            colorHex = 0xFF1E88E5,
            cutoffTime = "15:00",
            payoutMultiplier = 80.0
        )

        val targetDayTs = epochUtc(2026, Calendar.NOVEMBER, 27, 10)
        val otherDayTs = epochUtc(2026, Calendar.NOVEMBER, 26, 10)
        val targetDateKey = DailyDrawRegistryBuilder.dayKeyOf(targetDayTs, utc)
        val targetStartMs = DailyDrawRegistryBuilder.startOfDayMillis(targetDayTs, utc)

        val tickets = listOf(
            // Folio 1 at b1: two lines, one wins #42 (C$10 -> C$800), one loses #15
            sampleTicket("t1", "folio_1", "draw_am", "b1", "s1", "42", 10.0, targetDayTs),
            sampleTicket("t2", "folio_1", "draw_am", "b1", "s1", "15", 20.0, targetDayTs),
            // Folio 2 at b2: wins #42 (C$5 -> C$400)
            sampleTicket("t3", "folio_2", "draw_am", "b2", "s2", "42", 5.0, targetDayTs),
            // Folio 3 at b3: loses #99 (will become winner when modified to #99)
            sampleTicket("t4", "folio_3", "draw_am", "b3", "s1", "99", 25.0, targetDayTs),
            // Voided ticket on #42 -> must be ignored
            sampleTicket("t_void", "folio_void", "draw_am", "b1", "s1", "42", 100.0, targetDayTs, isVoided = true),
            // Different draw on same date -> must NOT be modified
            sampleTicket("t_pm", "folio_pm", "draw_pm", "b1", "s1", "42", 50.0, targetDayTs),
            // Different date on same draw -> must NOT be modified
            sampleTicket("t_old", "folio_old", "draw_am", "b1", "s1", "42", 50.0, otherDayTs),
            // External tenant ticket on same date & draw -> must NOT be modified
            sampleTicket("t_ext", "folio_ext", "draw_am", "b_ext", "s_ext", "42", 50.0, targetDayTs, tenantId = "TENANT_EXT_1")
        )

        // Step 1: Assign winning number #42
        val assignPlan = InternalWinningPayoutSyncEngine.buildSyncPlan(
            actor = owner,
            declaredDraw = drawAm,
            dailyIdentifier = "SRT-20261127-ABCD",
            winningNumber = "42",
            targetDateKey = targetDateKey,
            targetDateMillis = targetStartMs,
            allDraws = listOf(drawAm, drawPm),
            allBooths = listOf(b1, b2, b3, bExt),
            allUsers = listOf(owner, s1, s2, extSeller),
            allTickets = tickets,
            existingWinningSalesForDrawAndDate = emptyList(),
            existingSummary = null,
            serverNowMillis = targetDayTs + 7_200_000L,
            timeZone = utc
        )

        // Strictly only the 4 valid internal tickets for draw_am on 2026-11-27 were updated
        assertEquals(4, assignPlan.updatedTickets.size)
        assertEquals(setOf("t1", "t2", "t3", "t4"), assignPlan.updatedTickets.map { it.id }.toSet())

        val t1After = assignPlan.updatedTickets.first { it.id == "t1" }
        val t2After = assignPlan.updatedTickets.first { it.id == "t2" }
        val t3After = assignPlan.updatedTickets.first { it.id == "t3" }
        assertEquals(PrizePayoutStatus.PENDING_PAYOUT.name, t1After.prizePayoutStatus)
        assertEquals(800.0, t1After.prizeAmount, 0.001)
        assertEquals(PrizePayoutStatus.NO_WINNER.name, t2After.prizePayoutStatus)
        assertEquals(0.0, t2After.prizeAmount, 0.001)
        assertEquals(PrizePayoutStatus.PENDING_PAYOUT.name, t3After.prizePayoutStatus)
        assertEquals(400.0, t3After.prizeAmount, 0.001)

        // Two winning number sales records created in Pendiente de Pago
        assertEquals(2, assignPlan.winningNumberSalesToUpsert.size)
        assertTrue(assignPlan.winningNumberSalesToUpsert.all { it.payoutStatus == PrizePayoutStatus.PENDING_PAYOUT.name })

        // Executive summary checks
        val s = assignPlan.executiveSummary
        assertEquals(2, s.winningTicketCount) // folio_1 and folio_2
        assertEquals(2, s.pendingPayoutTicketCount)
        assertEquals(1200.0, s.totalPrizeAmount, 0.001) // (10 + 5) * 80
        assertEquals(2, s.internalBoothsWithWinnerCount) // b1, b2
        assertEquals(3, s.totalInternalBoothsCount) // b1, b2, b3 (excludes bExt)

        // Step 2: Owner modifies winning number from #42 -> #99
        val updatedTicketsMap = assignPlan.updatedTickets.associateBy { it.id }
        val ticketsAfterAssign = tickets.map { updatedTicketsMap[it.id] ?: it }

        val modifyPlan = InternalWinningPayoutSyncEngine.buildSyncPlan(
            actor = owner,
            declaredDraw = drawAm,
            dailyIdentifier = "SRT-20261127-ABCD",
            winningNumber = "99",
            targetDateKey = targetDateKey,
            targetDateMillis = targetStartMs,
            allDraws = listOf(drawAm, drawPm),
            allBooths = listOf(b1, b2, b3, bExt),
            allUsers = listOf(owner, s1, s2, extSeller),
            allTickets = ticketsAfterAssign,
            existingWinningSalesForDrawAndDate = assignPlan.winningNumberSalesToUpsert,
            existingSummary = assignPlan.executiveSummary,
            serverNowMillis = targetDayTs + 9_000_000L,
            timeZone = utc
        )

        // Old #42 winners reverted to NO_WINNER; new #99 winner marked PENDING_PAYOUT
        assertEquals(PrizePayoutStatus.NO_WINNER.name, modifyPlan.updatedTickets.first { it.id == "t1" }.prizePayoutStatus)
        assertEquals(PrizePayoutStatus.NO_WINNER.name, modifyPlan.updatedTickets.first { it.id == "t3" }.prizePayoutStatus)
        val t4After = modifyPlan.updatedTickets.first { it.id == "t4" }
        assertEquals(PrizePayoutStatus.PENDING_PAYOUT.name, t4After.prizePayoutStatus)
        assertEquals(2000.0, t4After.prizeAmount, 0.001) // 25 * 80

        // Obsolete #42 winning sale records flagged for deletion; 1 new #99 winning sale record in Pendiente de Pago
        assertEquals(2, modifyPlan.obsoleteWinningSaleIdsToDelete.size)
        assertEquals(1, modifyPlan.winningNumberSalesToUpsert.size)
        assertEquals("99", modifyPlan.winningNumberSalesToUpsert.first().winningNumber)
        assertEquals(PrizePayoutStatus.PENDING_PAYOUT.name, modifyPlan.winningNumberSalesToUpsert.first().payoutStatus)

        // Executive summary updated accurately for #99
        val s2Summary = modifyPlan.executiveSummary
        assertEquals("99", s2Summary.winningNumber)
        assertEquals(1, s2Summary.winningTicketCount) // folio_3
        assertEquals(1, s2Summary.pendingPayoutTicketCount)
        assertEquals(2000.0, s2Summary.totalPrizeAmount, 0.001)
        assertEquals(1, s2Summary.internalBoothsWithWinnerCount) // b3
        assertEquals(3, s2Summary.totalInternalBoothsCount) // b1, b2, b3
    }

    @Test
    fun generalRule_winningNumberStatusCanOnlyChangeWhenStatusIsPendingPayout() {
        val now = epochUtc(2026, Calendar.NOVEMBER, 27, 12)
        val baseLine = sampleTicket("t_win", "folio_win", "draw_am", "b1", "s1", "42", 10.0, now)

        val pendingLine = baseLine.copy(
            declaredWinningNumber = "42",
            prizeAmount = 800.0,
            prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
            isPrizePaid = false
        )
        val paidLine = pendingLine.copy(
            prizePayoutStatus = PrizePayoutStatus.PAID.name,
            isPrizePaid = true,
            prizePaidAt = now + 60_000L
        )
        val noWinnerLine = baseLine.copy(prizePayoutStatus = PrizePayoutStatus.NO_WINNER.name)
        val noneLine = baseLine.copy(prizePayoutStatus = PrizePayoutStatus.NONE.name)
        val voidedPendingLine = pendingLine.copy(isVoided = true)

        // Only PENDING_PAYOUT is allowed to change status
        assertTrue(InternalWinningPayoutSyncEngine.validateWinningLinesStatusChange(listOf(pendingLine)).isSuccess)
        assertTrue(InternalWinningPayoutSyncEngine.validateWinningLinesStatusChange(listOf(paidLine)).isFailure)
        assertTrue(InternalWinningPayoutSyncEngine.validateWinningLinesStatusChange(listOf(noWinnerLine)).isFailure)
        assertTrue(InternalWinningPayoutSyncEngine.validateWinningLinesStatusChange(listOf(noneLine)).isFailure)
        assertTrue(InternalWinningPayoutSyncEngine.validateWinningLinesStatusChange(listOf(voidedPendingLine)).isFailure)

        // Even if TicketSaleEntity looks pending, a PAID WinningNumberSaleEntity must block any status change
        val paidWinningSaleRecord = WinningNumberSaleEntity(
            id = InternalWinningPayoutSyncEngine.winningSaleRecordIdFor("draw_am", "2026-11-27", pendingLine.id),
            tenantId = SecurityConstants.TENANT_INTERNAL,
            ticketSaleId = pendingLine.id,
            ticketFolioUuid = pendingLine.ticketFolioUuid,
            qrCodeHash = pendingLine.qrCodeHash,
            drawId = "draw_am",
            drawName = "Mañana",
            drawDateKey = "2026-11-27",
            drawDateMillis = now,
            boothId = "b1",
            boothCode = "PST-001",
            boothName = "Puesto PST-001",
            sellerId = "s1",
            sellerName = "User s1",
            sellerRole = UserRole.SELLER.name,
            winningNumber = "42",
            betAmount = 10.0,
            payoutMultiplier = 80.0,
            prizeAmount = 800.0,
            payoutStatus = PrizePayoutStatus.PAID.name,
            paidAt = now + 60_000L,
            saleCreatedAt = now
        )
        assertTrue(
            InternalWinningPayoutSyncEngine.validateWinningLinesStatusChange(
                winningLines = listOf(pendingLine),
                existingWinningSales = listOf(paidWinningSaleRecord)
            ).isFailure
        )
    }

    @Test
    fun modifyWinningNumber_preservesAlreadyPaidWinningNumberAndOnlyChangesPendingOnes() {
        val owner = sampleUser("owner1", UserRole.OWNER)
        val s1 = sampleUser("s1", UserRole.SELLER)
        val b1 = sampleBooth("b1", "PST-001", "s1")
        val drawAm = DrawEntity(
            id = "draw_am",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Mañana",
            colorHex = 0xFF00897B,
            cutoffTime = "11:00",
            payoutMultiplier = 80.0
        )
        val targetDayTs = epochUtc(2026, Calendar.NOVEMBER, 27, 10)
        val targetDateKey = DailyDrawRegistryBuilder.dayKeyOf(targetDayTs, utc)
        val targetStartMs = DailyDrawRegistryBuilder.startOfDayMillis(targetDayTs, utc)

        // Two tickets won #42: t_paid is ALREADY PAID, t_pending is still PENDING_PAYOUT
        val tPaid = sampleTicket("t_paid", "folio_paid", "draw_am", "b1", "s1", "42", 10.0, targetDayTs).copy(
            declaredWinningNumber = "42",
            prizeAmount = 800.0,
            prizePaidAmount = 800.0,
            isPrizePaid = true,
            prizePaidAt = targetDayTs + 10_000L,
            prizePayoutStatus = PrizePayoutStatus.PAID.name
        )
        val tPending = sampleTicket("t_pending", "folio_pending", "draw_am", "b1", "s1", "42", 5.0, targetDayTs).copy(
            declaredWinningNumber = "42",
            prizeAmount = 400.0,
            isPrizePaid = false,
            prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name
        )
        val tNewWinner = sampleTicket("t_new", "folio_new", "draw_am", "b1", "s1", "99", 20.0, targetDayTs)

        val paidWinRecord = WinningNumberSaleEntity(
            id = InternalWinningPayoutSyncEngine.winningSaleRecordIdFor("draw_am", targetDateKey, "t_paid"),
            tenantId = SecurityConstants.TENANT_INTERNAL,
            ticketSaleId = "t_paid",
            ticketFolioUuid = "folio_paid",
            qrCodeHash = "QR-t_paid",
            drawId = "draw_am",
            drawName = "Mañana",
            drawDateKey = targetDateKey,
            drawDateMillis = targetStartMs,
            boothId = "b1",
            boothCode = "PST-001",
            boothName = "Puesto PST-001",
            sellerId = "s1",
            sellerName = "User s1",
            sellerRole = UserRole.SELLER.name,
            winningNumber = "42",
            betAmount = 10.0,
            payoutMultiplier = 80.0,
            prizeAmount = 800.0,
            payoutStatus = PrizePayoutStatus.PAID.name,
            paidAt = targetDayTs + 10_000L,
            saleCreatedAt = targetDayTs
        )
        val pendingWinRecord = paidWinRecord.copy(
            id = InternalWinningPayoutSyncEngine.winningSaleRecordIdFor("draw_am", targetDateKey, "t_pending"),
            ticketSaleId = "t_pending",
            ticketFolioUuid = "folio_pending",
            qrCodeHash = "QR-t_pending",
            betAmount = 5.0,
            prizeAmount = 400.0,
            payoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
            paidAt = null
        )

        val modifyPlan = InternalWinningPayoutSyncEngine.buildSyncPlan(
            actor = owner,
            declaredDraw = drawAm,
            dailyIdentifier = "SRT-20261127-PAID",
            winningNumber = "99",
            targetDateKey = targetDateKey,
            targetDateMillis = targetStartMs,
            allDraws = listOf(drawAm),
            allBooths = listOf(b1),
            allUsers = listOf(owner, s1),
            allTickets = listOf(tPaid, tPending, tNewWinner),
            existingWinningSalesForDrawAndDate = listOf(paidWinRecord, pendingWinRecord),
            existingSummary = null,
            serverNowMillis = targetDayTs + 60_000L,
            timeZone = utc
        )

        // Already PAID winning ticket must NOT be altered or reverted to NO_WINNER
        assertTrue("Already PAID winning ticket must not be mutated in updatedTickets", modifyPlan.updatedTickets.none { it.id == "t_paid" })
        // PENDING_PAYOUT winning ticket IS allowed to change to NO_WINNER
        assertEquals(PrizePayoutStatus.NO_WINNER.name, modifyPlan.updatedTickets.first { it.id == "t_pending" }.prizePayoutStatus)
        // New #99 winner enters PENDING_PAYOUT
        assertEquals(PrizePayoutStatus.PENDING_PAYOUT.name, modifyPlan.updatedTickets.first { it.id == "t_new" }.prizePayoutStatus)
        // Only the PENDING_PAYOUT obsolete record is flagged for deletion; PAID record is preserved
        assertEquals(listOf(pendingWinRecord.id), modifyPlan.obsoleteWinningSaleIdsToDelete)
    }
}
