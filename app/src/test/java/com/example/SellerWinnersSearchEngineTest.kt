package com.example

import com.example.data.local.*
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.data.repository.TicketNumberIdCodec
import com.example.data.repository.TicketReplicationEvaluator
import com.example.security.SecurityConstants
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SellerWinnersSearchEngineTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcDateMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int = 10): Long {
        val cal = Calendar.getInstance(utc).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun searchBoothWinners_separatesPendingAndPaid_andComputesPrizeTotals() {
        val saleDate = utcDateMillis(2026, Calendar.NOVEMBER, 27, 10)
        val draw = DrawEntity(
            id = "draw_1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Diaria 11 AM",
            cutoffTime = "10:55",
            payoutMultiplier = 70.0,
            maxTotalRiskCap = 10_000.0,
            winningNumber = "25",
            colorHex = 0xFF006D77
        )
        val booth = BoothEntity(
            id = "booth_1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = "admin_1",
            boothCode = "PST-001",
            name = "Puesto Central",
            location = "Centro",
            assignedSellerId = "seller_1",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = draw.id
        )
        val seller = UserEntity(
            id = "seller_1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = "vendedor1",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            fullName = "Carlos Vendedor",
            role = UserRole.SELLER.name
        )
        val rotator = UserEntity(
            id = "rotator_1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = "rotador1",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            fullName = "Ana Rotadora",
            role = UserRole.ROTATOR.name
        )

        val pendingTicket = TicketSaleEntity(
            id = "t_1",
            ticketFolioUuid = "folio-pending-001",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            sellerId = seller.id,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "25",
            amount = 10.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-PEND01",
            physicalPrinted = true,
            isPrizePaid = false,
            declaredWinningNumber = "25",
            prizeAmount = 700.0,
            prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
            createdAt = saleDate
        )
        val paidTicket = TicketSaleEntity(
            id = "t_2",
            ticketFolioUuid = "folio-paid-002",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            sellerId = rotator.id,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "25",
            amount = 20.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-PAID02",
            physicalPrinted = true,
            isPrizePaid = true,
            prizePaidAt = saleDate + 3_600_000L,
            declaredWinningNumber = "25",
            prizeAmount = 1400.0,
            prizePaidAmount = 1400.0,
            prizePaidByUserId = rotator.id,
            prizePaidByName = rotator.fullName,
            prizePaidByRole = UserRole.ROTATOR.name,
            prizePaidNote = "Entregado en efectivo",
            prizePayoutStatus = PrizePayoutStatus.PAID.name,
            createdAt = saleDate + 60_000L
        )
        val nonWinnerTicket = TicketSaleEntity(
            id = "t_3",
            ticketFolioUuid = "folio-lose-003",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            sellerId = seller.id,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "09",
            amount = 50.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-LOSE03",
            physicalPrinted = true,
            createdAt = saleDate
        )

        val result = SellerWinnersSearchEngine.searchBoothWinnersByDateAndDraw(
            booth = booth,
            selectedDateMillis = saleDate,
            drawId = draw.id,
            draws = listOf(draw),
            allTenantTickets = listOf(pendingTicket, paidTicket, nonWinnerTicket),
            allUsers = listOf(seller, rotator),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 7_200_000L,
            timeZone = utc
        )

        assertEquals("25", result.winningNumber)
        assertEquals(1, result.pendingCount)
        assertEquals(700.0, result.pendingPrizeTotal, 0.01)
        assertEquals(1, result.paidCount)
        assertEquals(1400.0, result.paidPrizeTotal, 0.01)
        assertEquals(2, result.totalWinnersCount)
        assertEquals(2100.0, result.totalPrizeAmount, 0.01)
        assertEquals("Entregado en efectivo", result.paidTickets.first().prizePaidNote)
        assertEquals(UserRole.ROTATOR, result.paidTickets.first().prizePaidByRole)

        // Verify QR lookup resolves winning ticket
        val qrLookup = SellerWinnersSearchEngine.findWinningTicketByQrOrFolio(
            rawInput = "PR1-PEND01",
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = listOf(pendingTicket, paidTicket, nonWinnerTicket),
            allUsers = listOf(seller, rotator),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 7_200_000L,
            timeZone = utc
        )
        assertTrue(qrLookup.isSuccess)
        assertEquals("folio-pending-001", qrLookup.getOrThrow().folioUuid)
        assertFalse(qrLookup.getOrThrow().isPrizePaid)
        assertTrue(qrLookup.getOrThrow().belongsToCurrentBooth)

        // Verify Finance evaluation splits paid vs pending accurately
        val financeEval = SellerWinnersSearchEngine.evaluateFinancePrizes(
            tickets = listOf(pendingTicket, paidTicket, nonWinnerTicket),
            draws = listOf(draw),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 7_200_000L,
            timeZone = utc
        )
        assertEquals(1, financeEval.paidTicketsCount)
        assertEquals(1400.0, financeEval.paidPrizeTotal, 0.01)
        assertEquals(1, financeEval.pendingTicketsCount)
        assertEquals(700.0, financeEval.pendingPrizeTotal, 0.01)
        assertEquals(2100.0, financeEval.declaredPrizeTotal, 0.01)
    }

    @Test
    fun manualAndQrVerification_enforcesWinningNumberUniqueId_andRejectsTicketFolioId() {
        val saleDate = utcDateMillis(2026, Calendar.NOVEMBER, 27, 10)
        val draw = DrawEntity(
            id = "draw_2",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Diaria 3 PM",
            cutoffTime = "14:55",
            payoutMultiplier = 70.0,
            maxTotalRiskCap = 10_000.0,
            winningNumber = "15",
            colorHex = 0xFF006D77
        )
        val booth = BoothEntity(
            id = "booth_2",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = "admin_1",
            boothCode = "PST-002",
            name = "Puesto Norte",
            location = "Norte",
            assignedSellerId = "seller_2",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = draw.id
        )
        val seller = UserEntity(
            id = "seller_2",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = "vendedor2",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            fullName = "Lucia Vendedora",
            role = UserRole.SELLER.name
        )

        val sharedFolio = "99aabbcc-1122-3344-5566-778899001122"
        val sharedQr = "PR1-ABCDEF-123456"
        val winningLineId = "a4f82c19-0000-4000-8000-111111111111"
        val losingLineId = "9d3e7b10-0000-4000-8000-222222222222"

        val winningLine = TicketSaleEntity(
            id = winningLineId,
            ticketFolioUuid = sharedFolio,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            sellerId = seller.id,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "15",
            amount = 10.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = sharedQr,
            physicalPrinted = true,
            createdAt = saleDate
        )
        val losingLine = winningLine.copy(
            id = losingLineId,
            number = "42",
            amount = 5.0
        )
        val allTickets = listOf(winningLine, losingLine)

        // 1. Codec format & QR payload backward compatibility with replication extractor
        val winNumCode = TicketNumberIdCodec.formatSoldNumberUniqueId(winningLineId)
        val loseNumCode = TicketNumberIdCodec.formatSoldNumberUniqueId(losingLineId)
        assertEquals("NUM-A4F8-2C19", winNumCode)
        assertEquals("NUM-9D3E-7B10", loseNumCode)

        val physicalQrPayload = TicketNumberIdCodec.buildQrPayload(
            qrCodeHash = sharedQr,
            numberAndSaleIds = listOf("15" to winningLineId, "42" to losingLineId)
        )
        assertEquals("PR1-ABCDEF-123456|N:15=NUM-A4F8-2C19,42=NUM-9D3E-7B10", physicalQrPayload)
        assertEquals(sharedQr, TicketReplicationEvaluator.extractTicketCodeFromQrPayload(physicalQrPayload))

        // 2. Manual lookup accepts the winning number's unique ID (formatted and case-insensitive)
        val okManual = SellerWinnersSearchEngine.findWinningTicketBySoldNumberUniqueId(
            rawNumberIdInput = "num-a4f8-2c19",
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(okManual.isSuccess)
        assertEquals(sharedFolio, okManual.getOrThrow().folioUuid)

        // 3. Manual lookup REJECTS entering Ticket Folio UUID, short Folio ID (#99AABBCC), and QR code (PR1-...)
        val rejectFolioUuid = SellerWinnersSearchEngine.findWinningTicketBySoldNumberUniqueId(
            rawNumberIdInput = sharedFolio,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(rejectFolioUuid.isFailure)

        val rejectShortFolio = SellerWinnersSearchEngine.findWinningTicketBySoldNumberUniqueId(
            rawNumberIdInput = "#99AABBCC",
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(rejectShortFolio.isFailure)

        val rejectQrManual = SellerWinnersSearchEngine.findWinningTicketBySoldNumberUniqueId(
            rawNumberIdInput = sharedQr,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(rejectQrManual.isFailure)

        // 4. Manual lookup REJECTS entering the non-winning number's unique ID from the same ticket
        val rejectLosingNum = SellerWinnersSearchEngine.findWinningTicketBySoldNumberUniqueId(
            rawNumberIdInput = loseNumCode,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(rejectLosingNum.isFailure)

        // 5. QR lookup ACCEPTS physical QR payload containing the authentic winning number ID
        val okQr = SellerWinnersSearchEngine.findWinningTicketByQrPayload(
            rawQrPayload = physicalQrPayload,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(okQr.isSuccess)
        assertEquals("NUM-A4F8-2C19", okQr.getOrThrow().verifiedWinningNumberId)

        // 6. QR lookup REJECTS plain PR1 code without embedded number IDs and tampered embedded IDs
        val rejectPlainQr = SellerWinnersSearchEngine.findWinningTicketByQrPayload(
            rawQrPayload = sharedQr,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(rejectPlainQr.isFailure)

        val rejectTamperedQr = SellerWinnersSearchEngine.findWinningTicketByQrPayload(
            rawQrPayload = "$sharedQr|N:15=NUM-FFFF-0000,42=$loseNumCode",
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(rejectTamperedQr.isFailure)

        // 7. Unified verifyPhysicalWinnerCode supports BOTH physical QR payload AND winning number code, while rejecting plain ticket IDs
        val unifiedQr = SellerWinnersSearchEngine.verifyPhysicalWinnerCode(
            rawCode = physicalQrPayload,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(unifiedQr.isSuccess)
        assertTrue(unifiedQr.getOrThrow().verifiedViaQr)
        assertFalse(unifiedQr.getOrThrow().ticket.isPrizePaid)

        val unifiedManual = SellerWinnersSearchEngine.verifyPhysicalWinnerCode(
            rawCode = winNumCode,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(unifiedManual.isSuccess)
        assertFalse(unifiedManual.getOrThrow().verifiedViaQr)
        assertEquals(winNumCode, unifiedManual.getOrThrow().manualWinningNumberId)

        val unifiedRejectTicketId = SellerWinnersSearchEngine.verifyPhysicalWinnerCode(
            rawCode = sharedQr,
            currentBooth = booth,
            draws = listOf(draw),
            booths = listOf(booth),
            allTenantTickets = allTickets,
            allUsers = listOf(seller),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            serverNowMillis = saleDate + 3_600_000L,
            timeZone = utc
        )
        assertTrue(unifiedRejectTicketId.isFailure)
    }

    @Test
    fun ownerOnlySoldNumberIdVisibilityPolicy() {
        fun userWith(role: UserRole) = UserEntity(
            id = "u_${role.name}",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = role.name.lowercase(),
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            fullName = role.labelEs,
            role = role.name
        )

        // ONLY Owner on Internal Booths is permitted
        assertTrue(SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(userWith(UserRole.OWNER), isInternalBooth = true))
        assertFalse(SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(userWith(UserRole.OWNER), isInternalBooth = false))

        // Every other role is strictly denied even on Internal Booths
        listOf(
            UserRole.MANAGEMENT,
            UserRole.ADMINISTRATOR,
            UserRole.CASHIER,
            UserRole.HR,
            UserRole.SELLER,
            UserRole.ROTATOR
        ).forEach { role ->
            assertFalse(
                "Role ${role.name} must NOT view sold number unique ID",
                SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(userWith(role), isInternalBooth = true)
            )
        }
        assertFalse(SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(null, isInternalBooth = true))
    }

    @Test
    fun evaluatePendingPrizesForHandoverAccountsForCajaDeliveries() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = 1_764_260_000_000L
        val draw = DrawEntity(
            id = "draw_handover",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Noche 9PM",
            colorHex = 0xFF0E6E6E,
            cutoffTime = "21:00",
            payoutMultiplier = 80.0,
            winningNumber = "27",
            isClosed = true
        )
        val boothA = BoothEntity(
            id = "booth_a",
            boothCode = "PST-A",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = "admin_1",
            name = "Puesto A",
            location = "A",
            assignedSellerId = "s_a",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = draw.id
        )
        val boothOtherAdmin = boothA.copy(id = "booth_other", boothCode = "PST-B", adminId = "admin_2", name = "Puesto B")

        val pendingTicketA = TicketSaleEntity(
            id = "sale_pending_a",
            ticketFolioUuid = "folio_pending_a",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            boothId = boothA.id,
            boothCode = boothA.boothCode,
            boothName = boothA.name,
            sellerId = "s_a",
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "27",
            amount = 10.0, // prize = 800.0
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-PEND-A",
            physicalPrinted = true,
            isPrizePaid = false,
            prizeAmount = 800.0,
            prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
            createdAt = now
        )
        val paidTicketA = pendingTicketA.copy(
            id = "sale_paid_a",
            ticketFolioUuid = "folio_paid_a",
            amount = 5.0, // prize = 400.0
            qrCodeHash = "PR1-PAID-A",
            isPrizePaid = true,
            prizeAmount = 400.0,
            prizePaidAmount = 400.0,
            prizePayoutStatus = PrizePayoutStatus.PAID.name
        )
        val pendingOtherAdmin = pendingTicketA.copy(
            id = "sale_other",
            ticketFolioUuid = "folio_other",
            boothId = boothOtherAdmin.id,
            boothCode = boothOtherAdmin.boothCode,
            boothName = boothOtherAdmin.name,
            amount = 20.0, // prize = 1600.0
            prizeAmount = 1600.0,
            qrCodeHash = "PR1-OTHER"
        )

        val rejectedHandover = CashHandoverEntity(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            fromUserId = "admin_1",
            fromUserName = "Admin 1",
            toRole = UserRole.CASHIER.name,
            type = HandoverType.ADMIN_TO_CASHIER.name,
            grossAmount = 1000.0,
            boothDeductions = 0.0,
            substituteExpenses = 0.0,
            pendingPrizesAmount = 800.0,
            pendingPrizesTicketCount = 1,
            netAmount = 1800.0,
            notesEnc = "",
            status = ApprovalStatus.REJECTED.name
        )

        // Rejected handover must NOT reduce required pending prizes
        val beforeDelivery = SellerWinnersSearchEngine.evaluatePendingPrizesForHandover(
            booths = listOf(boothA, boothOtherAdmin),
            tickets = listOf(pendingTicketA, paidTicketA, pendingOtherAdmin),
            draws = listOf(draw),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            existingHandovers = listOf(rejectedHandover),
            actorRole = UserRole.ADMINISTRATOR,
            actorUserId = "admin_1",
            serverNowMillis = now + 60_000L,
            timeZone = utc
        )
        assertEquals(1, beforeDelivery.totalPendingTicketsCount)
        assertEquals(800.0, beforeDelivery.totalPendingPrizeAmount, 0.001)
        assertEquals(800.0, beforeDelivery.remainingPendingPrizesToDeliver, 0.001)
        assertEquals(400.0, beforeDelivery.totalPaidPrizeAmount, 0.001)

        // Once Admin delivers 800.0 in an approved/pending handover, remaining drops to 0.0
        val validHandover = rejectedHandover.copy(id = "h_valid", status = ApprovalStatus.LOCKED_PENDING.name)
        val afterDelivery = SellerWinnersSearchEngine.evaluatePendingPrizesForHandover(
            booths = listOf(boothA, boothOtherAdmin),
            tickets = listOf(pendingTicketA, paidTicketA, pendingOtherAdmin),
            draws = listOf(draw),
            dailyRegistry = emptyList(),
            finishedRecords = emptyList(),
            existingHandovers = listOf(rejectedHandover, validHandover),
            actorRole = UserRole.ADMINISTRATOR,
            actorUserId = "admin_1",
            serverNowMillis = now + 60_000L,
            timeZone = utc
        )
        assertEquals(800.0, afterDelivery.alreadyDeliveredToCajaAmount, 0.001)
        assertEquals(0.0, afterDelivery.remainingPendingPrizesToDeliver, 0.001)
    }
}

