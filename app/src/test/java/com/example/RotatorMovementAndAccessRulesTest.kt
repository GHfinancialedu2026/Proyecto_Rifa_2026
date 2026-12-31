package com.example

import com.example.data.local.*
import com.example.data.repository.RotatorActivityType
import com.example.data.repository.RotatorAssignmentEngine
import com.example.data.repository.RotatorMovementReportEngine
import com.example.data.repository.SellerFinanzasEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RotatorMovementAndAccessRulesTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun millisOf(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun makeUser(
        id: String,
        name: String,
        role: UserRole,
        comp: CompensationType = CompensationType.PERCENTAGE,
        commissionPct: Double = 10.0
    ) = UserEntity(
        id = id,
        tenantId = "internal_banca",
        username = id,
        fullName = name,
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "000000",
        role = role.name,
        compensationType = comp.name,
        commissionPct = commissionPct,
        isActive = true
    )

    private fun makeBooth(id: String, name: String, titularSellerId: String) = BoothEntity(
        id = id,
        tenantId = "internal_banca",
        adminId = "admin_1",
        assignedSellerId = titularSellerId,
        name = name,
        location = "Centro",
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "draw_11am,draw_3pm",
        isSuspended = false
    )

    private fun makeDraw(id: String, name: String, cutoff: String) = DrawEntity(
        id = id,
        tenantId = "internal_banca",
        name = name,
        colorHex = 0xFF1565C0,
        cutoffTime = cutoff,
        isClosed = false,
        isAutoBlocked = false
    )

    private fun makeTicket(
        folio: String,
        booth: BoothEntity,
        draw: DrawEntity,
        sellerId: String,
        number: String,
        amount: Double,
        createdAt: Long,
        isPrizePaid: Boolean = false,
        prizePayoutStatus: String = PrizePayoutStatus.NONE.name,
        prizePaidAt: Long? = null,
        prizePaidAmount: Double = 0.0,
        prizePaidByUserId: String = "",
        prizePaidByName: String = "",
        prizePaidByRole: String = ""
    ) = TicketSaleEntity(
        ticketFolioUuid = folio,
        tenantId = "internal_banca",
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
        prizePayoutStatus = prizePayoutStatus,
        prizePaidAt = prizePaidAt,
        prizePaidAmount = prizePaidAmount,
        prizePaidByUserId = prizePaidByUserId,
        prizePaidByName = prizePaidByName,
        prizePaidByRole = prizePaidByRole,
        createdAt = createdAt
    )

    @Test
    fun activeTitularSellerBlocksRotatorFromSellingOnSameBooth() {
        val seller = makeUser("seller_1", "Ana Titular", UserRole.SELLER)
        val rotator = makeUser("rot_1", "Carlos Rotador", UserRole.ROTATOR)
        val booth = makeBooth("booth_1", "Puesto Central", seller.id)
        val draw11 = makeDraw("draw_11am", "Sorteo 11 AM", "11:00")
        val nowMs = millisOf(2026, 12, 7, 9, 30)
        val todayKey = RotatorAssignmentEngine.dayKeyOf(nowMs, tz)

        val assignment = RotatorBoothAssignmentEntity(
            id = "asg_1",
            tenantId = "internal_banca",
            adminId = "admin_1",
            adminName = "Admin",
            boothId = booth.id,
            boothName = booth.name,
            previousSellerId = seller.id,
            previousSellerName = seller.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            allDraws = false,
            targetDrawIdsCsv = draw11.id,
            targetDrawNames = draw11.name,
            startDateKey = todayKey,
            endDateKey = todayKey,
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )

        // When titular seller has an active session in the system on booth_1, rotator is BLOCKED
        val blockedResult = RotatorAssignmentEngine.authorizeUserSale(
            user = rotator,
            preferredBooth = booth,
            draw = draw11,
            targetDateKey = todayKey,
            tenantBooths = listOf(booth),
            assignments = listOf(assignment),
            drawsById = mapOf(draw11.id to draw11),
            serverNowMillis = nowMs,
            timeZone = tz,
            activeSellerBoothSessions = mapOf(booth.id to seller.id)
        )
        assertFalse(blockedResult.authorized)
        assertTrue(blockedResult.denialReason.orEmpty().contains("activo en el sistema", ignoreCase = true))

        // Once titular seller logs out (session cleared), rotator IS authorized for assigned booth/draw/date
        val allowedResult = RotatorAssignmentEngine.authorizeUserSale(
            user = rotator,
            preferredBooth = booth,
            draw = draw11,
            targetDateKey = todayKey,
            tenantBooths = listOf(booth),
            assignments = listOf(assignment),
            drawsById = mapOf(draw11.id to draw11),
            serverNowMillis = nowMs,
            timeZone = tz,
            activeSellerBoothSessions = emptyMap()
        )
        assertTrue(allowedResult.authorized)
        assertEquals(booth.id, allowedResult.booth?.id)

        // Rotator CANNOT sell on an unassigned draw (3 PM) even when titular seller is logged out
        val draw3 = makeDraw("draw_3pm", "Sorteo 3 PM", "15:00")
        val wrongDrawResult = RotatorAssignmentEngine.authorizeUserSale(
            user = rotator,
            preferredBooth = booth,
            draw = draw3,
            targetDateKey = todayKey,
            tenantBooths = listOf(booth),
            assignments = listOf(assignment),
            drawsById = mapOf(draw11.id to draw11, draw3.id to draw3),
            serverNowMillis = nowMs,
            timeZone = tz,
            activeSellerBoothSessions = emptyMap()
        )
        assertFalse(wrongDrawResult.authorized)
    }

    @Test
    fun dailyHandoverReportDeductsPrizesPaidByRotatorAndLogsAllActionsStrictlyPerDay() {
        val seller = makeUser("seller_1", "Ana Titular", UserRole.SELLER)
        val rotator = makeUser("rot_1", "Carlos Rotador", UserRole.ROTATOR)
        val booth = makeBooth("booth_1", "Puesto Central", seller.id)
        val draw11 = makeDraw("draw_11am", "Sorteo 11 AM", "11:00")
        val draw3 = makeDraw("draw_3pm", "Sorteo 3 PM", "15:00")

        val day1Morning = millisOf(2026, 12, 7, 10, 0)
        val day1Afternoon = millisOf(2026, 12, 7, 14, 0)
        val day1PayTime = millisOf(2026, 12, 7, 14, 30)
        val day1VoidTime = millisOf(2026, 12, 7, 14, 45)
        val prevDay = millisOf(2026, 12, 6, 10, 0)

        val tRot1 = makeTicket("FOLIO-ROT-001", booth, draw11, rotator.id, "14", 500.0, day1Morning)
        val tRot2 = makeTicket("FOLIO-ROT-002", booth, draw3, rotator.id, "25", 300.0, day1Afternoon)
        val tPaidByRotatorToday = makeTicket(
            folio = "FOLIO-WIN-099",
            booth = booth,
            draw = draw11,
            sellerId = seller.id,
            number = "07",
            amount = 10.0,
            createdAt = prevDay,
            isPrizePaid = true,
            prizePayoutStatus = PrizePayoutStatus.PAID.name,
            prizePaidAt = day1PayTime,
            prizePaidAmount = 250.0,
            prizePaidByUserId = rotator.id,
            prizePaidByName = rotator.fullName,
            prizePaidByRole = UserRole.ROTATOR.name
        )
        val tRotPrevDay = makeTicket("FOLIO-ROT-OLD", booth, draw11, rotator.id, "88", 999.0, prevDay)

        val voidReport = DeletedTicketReportEntity(
            id = "void_1",
            tenantId = "internal_banca",
            ticketFolioUuid = "FOLIO-VOID-003",
            shortTicketId = "VOID0003",
            qrCodeHash = "QR-VOID-003",
            boothId = booth.id,
            boothCode = booth.displayBoothCode,
            boothName = booth.name,
            drawId = draw3.id,
            drawName = draw3.name,
            drawDateKey = "2026-12-07",
            originalSellerId = rotator.id,
            originalSellerName = rotator.fullName,
            originalSellerRole = UserRole.ROTATOR.name,
            deletedByUserId = rotator.id,
            deletedByName = rotator.fullName,
            deletedByRole = UserRole.ROTATOR.name,
            numbersCount = 1,
            numbersSummary = "99(C$50)",
            totalAmount = 50.0,
            reason = "Error de digitación",
            originalSoldAt = day1Afternoon,
            deletedAt = day1VoidTime
        )

        val report = RotatorMovementReportEngine.buildDailyHandoverReport(
            booth = booth,
            targetDateKey = "2026-12-07",
            targetRotatorId = rotator.id,
            tickets = listOf(tRot1, tRot2, tPaidByRotatorToday, tRotPrevDay),
            winningNumberSales = emptyList(),
            deletedTicketReports = listOf(voidReport),
            draws = listOf(draw11, draw3),
            users = listOf(seller, rotator),
            assignments = emptyList(),
            timeZone = tz
        )

        assertEquals(2, report.salesByDraw.size)
        assertEquals(800.0, report.totalSales, 0.001)
        assertEquals(1, report.paidWinningTickets.size)
        assertEquals(250.0, report.totalPrizesPaid, 0.001)
        assertEquals(550.0, report.netDeliverable, 0.001)
        assertEquals(1, report.voidedTicketsCount)
        assertEquals(50.0, report.voidedTicketsAmount, 0.001)

        val actionTypes = report.activityLog.map { it.type }.toSet()
        assertTrue(RotatorActivityType.SALE in actionTypes)
        assertTrue(RotatorActivityType.PRIZE_PAYOUT in actionTypes)
        assertTrue(RotatorActivityType.TICKET_VOID in actionTypes)

        val printable = RotatorMovementReportEngine.formatPrintableDailyHandoverReport(
            report = report,
            brandName = "Mi Banca",
            requestedByLabel = seller.fullName,
            timeZone = tz
        )
        assertTrue(printable.lines.any { it.contains("C$ 550") })
        assertTrue(printable.lines.any { it.contains("C$ 250") })
    }

    @Test
    fun percentageSellerFinanzasOmitsRotatorSalesAndComputesExcludedSummary() {
        val seller = makeUser("seller_1", "Ana Titular", UserRole.SELLER, CompensationType.PERCENTAGE, 10.0)
        val rotator = makeUser("rot_1", "Carlos Rotador", UserRole.ROTATOR)
        val booth = makeBooth("booth_1", "Puesto Central", seller.id)
        val draw11 = makeDraw("draw_11am", "Sorteo 11 AM", "11:00")
        val draw3 = makeDraw("draw_3pm", "Sorteo 3 PM", "15:00")

        val day1 = millisOf(2026, 12, 6, 10, 0)
        val day2 = millisOf(2026, 12, 7, 14, 0)

        val sellerTicket = makeTicket("F-SEL-1", booth, draw11, seller.id, "10", 1000.0, day1)
        val rotTicket1 = makeTicket("F-ROT-1", booth, draw3, rotator.id, "20", 400.0, day1)
        val rotTicket2 = makeTicket("F-ROT-2", booth, draw11, rotator.id, "30", 600.0, day2)

        val allTickets = listOf(sellerTicket, rotTicket1, rotTicket2)
        val sellerRows = SellerFinanzasEngine.buildSellerSalesRows(
            seller = seller,
            tenantId = "internal_banca",
            persistedFinishedRecords = emptyList(),
            draws = listOf(draw11, draw3),
            tickets = allTickets,
            dailyRegistry = emptyList(),
            serverNowMillis = day2,
            timeZone = tz
        )
        assertEquals(1, sellerRows.size)
        assertEquals(1000.0, sellerRows.sumOf { it.totalSales }, 0.001)

        val commissionSummary = SellerFinanzasEngine.computeCommissionSummary(
            seller = seller,
            filteredRows = sellerRows,
            startDateMillis = null,
            endDateMillis = null,
            substituteShifts = emptyList(),
            internalLoans = emptyList(),
            payrollReceipts = emptyList(),
            timeZone = tz
        )
        assertEquals(100.0, commissionSummary.grossCommissionEarned, 0.001)
        assertEquals(0.0, commissionSummary.rotatorShiftDeductions, 0.001)
        assertEquals(100.0, commissionSummary.estimatedNetCommissionPayable, 0.001)

        val rotSummary = SellerFinanzasEngine.buildBoothRotatorExcludedSummary(
            seller = seller,
            booth = booth,
            tickets = allTickets,
            draws = listOf(draw11, draw3),
            users = listOf(seller, rotator),
            assignments = emptyList(),
            startDateMillis = null,
            endDateMillis = null,
            drawIdFilter = "",
            timeZone = tz
        )
        assertEquals(1000.0, rotSummary.totalRotatorSales, 0.001)
        assertEquals(2, rotSummary.totalRotatorDrawsCount)
        assertEquals(listOf("07/12/2026", "06/12/2026"), rotSummary.distinctDatesDisplay)
    }

    @Test
    fun rotatorConflictCheckDeniesCrossBoothOverlapAndAllowsDifferentDrawOrDate() {
        val sellerA = makeUser("seller_a", "Ana Titular", UserRole.SELLER)
        val sellerB = makeUser("seller_b", "Luis Titular", UserRole.SELLER)
        val rotator = makeUser("rot_1", "Carlos Rotador", UserRole.ROTATOR)
        val boothA = makeBooth("booth_a", "Puesto Norte", sellerA.id)
        val boothB = makeBooth("booth_b", "Puesto Sur", sellerB.id)
        val draw11 = makeDraw("draw_11am", "Sorteo 11 AM", "11:00")
        val draw3 = makeDraw("draw_3pm", "Sorteo 3 PM", "15:00")
        val nowMs = millisOf(2026, 12, 7, 9, 0)
        val todayKey = "2026-12-07"
        val tomorrowKey = "2026-12-08"

        val existingOnBoothA = RotatorBoothAssignmentEntity(
            id = "asg_a",
            tenantId = "internal_banca",
            adminId = "admin_1",
            adminName = "Admin",
            boothId = boothA.id,
            boothName = boothA.name,
            previousSellerId = sellerA.id,
            previousSellerName = sellerA.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            allDraws = false,
            targetDrawIdsCsv = draw11.id,
            targetDrawNames = draw11.name,
            startDateKey = todayKey,
            endDateKey = todayKey,
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )

        val drawsById = mapOf(draw11.id to draw11, draw3.id to draw3)
        val boothsById = mapOf(boothA.id to boothA, boothB.id to boothB)

        // Same rotator + Booth B + same date + same draw (11 AM) => DENIED (cross-booth inconsistency)
        val crossBoothConflict = RotatorAssignmentEngine.checkRotatorAssignmentConflicts(
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            targetBooth = boothB,
            coveredDraws = listOf(draw11),
            dateKeys = listOf(todayKey),
            existingAssignments = listOf(existingOnBoothA),
            drawsById = drawsById,
            boothsById = boothsById,
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertTrue(crossBoothConflict != null)
        assertFalse(crossBoothConflict!!.isSameBooth)
        assertEquals(draw11.id, crossBoothConflict.conflictingDraw.id)
        assertTrue(crossBoothConflict.message.contains("inconsistencia", ignoreCase = true))

        // Same rotator + Booth B + same date + DIFFERENT draw (3 PM) => ALLOWED
        val differentDrawConflict = RotatorAssignmentEngine.checkRotatorAssignmentConflicts(
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            targetBooth = boothB,
            coveredDraws = listOf(draw3),
            dateKeys = listOf(todayKey),
            existingAssignments = listOf(existingOnBoothA),
            drawsById = drawsById,
            boothsById = boothsById,
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertEquals(null, differentDrawConflict)

        // Same rotator + Booth B + DIFFERENT date (tomorrow) + same draw (11 AM) => ALLOWED
        val differentDateConflict = RotatorAssignmentEngine.checkRotatorAssignmentConflicts(
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            targetBooth = boothB,
            coveredDraws = listOf(draw11),
            dateKeys = listOf(tomorrowKey),
            existingAssignments = listOf(existingOnBoothA),
            drawsById = drawsById,
            boothsById = boothsById,
            serverNowMillis = nowMs,
            timeZone = tz
        )
        assertEquals(null, differentDateConflict)
    }

    @Test
    fun activeRotatorWindowLocksTitularSellerUntilAssignedDrawFinishes() {
        val seller = makeUser("seller_1", "Ana Titular", UserRole.SELLER).copy(administratorId = "admin_1")
        val rotator = makeUser("rot_1", "Carlos Rotador", UserRole.ROTATOR).copy(administratorId = "admin_1")
        val booth = makeBooth("booth_1", "Puesto Central", seller.id)
        val draw11 = makeDraw("draw_11am", "Sorteo 11 AM", "11:00")
        val draw3 = makeDraw("draw_3pm", "Sorteo 3 PM", "15:00")
        val todayKey = "2026-12-07"
        val tomorrowKey = "2026-12-08"

        val morningAssignment = RotatorBoothAssignmentEntity(
            id = "asg_11am",
            tenantId = "internal_banca",
            adminId = "admin_1",
            adminName = "Admin",
            boothId = booth.id,
            boothName = booth.name,
            previousSellerId = seller.id,
            previousSellerName = seller.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            allDraws = false,
            targetDrawIdsCsv = draw11.id,
            targetDrawNames = draw11.name,
            startDateKey = todayKey,
            endDateKey = todayKey,
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )

        // At 09:30 AM, 11 AM draw is the active draw window -> Seller MUST be locked
        val at0930 = millisOf(2026, 12, 7, 9, 30)
        val lockAt0930 = RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = seller,
            booth = booth,
            assignments = listOf(morningAssignment),
            draws = listOf(draw11, draw3),
            serverNowMillis = at0930,
            timeZone = tz
        )
        assertTrue(lockAt0930 != null)
        assertEquals(draw11.id, lockAt0930!!.activeDraw.id)

        // authorizeUserSale for Seller MUST also deny selling during active rotator window (even on 3 PM)
        val saleAttemptLocked = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = draw3,
            targetDateKey = todayKey,
            tenantBooths = listOf(booth),
            assignments = listOf(morningAssignment),
            drawsById = mapOf(draw11.id to draw11, draw3.id to draw3),
            serverNowMillis = at0930,
            timeZone = tz
        )
        assertFalse(saleAttemptLocked.authorized)

        // At 11:15 AM, 11 AM draw finished and 3 PM is now active (not assigned to rotator) -> Seller UNLOCKED
        val at1115 = millisOf(2026, 12, 7, 11, 15)
        val lockAt1115 = RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = seller,
            booth = booth,
            assignments = listOf(morningAssignment),
            draws = listOf(draw11, draw3),
            serverNowMillis = at1115,
            timeZone = tz
        )
        assertEquals(null, lockAt1115)

        // At 11:15 AM, if rotator is assigned to 3 PM -> Seller LOCKED again
        val afternoonAssignment = morningAssignment.copy(
            id = "asg_3pm",
            targetDrawIdsCsv = draw3.id,
            targetDrawNames = draw3.name
        )
        val lockAt1115Afternoon = RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = seller,
            booth = booth,
            assignments = listOf(afternoonAssignment),
            draws = listOf(draw11, draw3),
            serverNowMillis = at1115,
            timeZone = tz
        )
        assertTrue(lockAt1115Afternoon != null)
        assertEquals(draw3.id, lockAt1115Afternoon!!.activeDraw.id)

        // Future assignment (tomorrow) does NOT lock seller today at 09:30 AM
        val tomorrowAssignment = morningAssignment.copy(
            id = "asg_tomorrow",
            startDateKey = tomorrowKey,
            endDateKey = tomorrowKey
        )
        val lockForTomorrow = RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = seller,
            booth = booth,
            assignments = listOf(tomorrowAssignment),
            draws = listOf(draw11, draw3),
            serverNowMillis = at0930,
            timeZone = tz
        )
        assertEquals(null, lockForTomorrow)
    }

    @Test
    fun finishedDrawsAreBlockedWhenAssigningRotatorForTodayOnly() {
        val draw11 = makeDraw("draw_11am", "Sorteo 11 AM", "11:00")
        val draw3 = makeDraw("draw_3pm", "Sorteo 3 PM", "15:00")
        val draw9 = makeDraw("draw_9pm", "Sorteo 9 PM", "21:00")
        val allDraws = listOf(draw11, draw3, draw9)

        val todayKey = "2026-12-07"
        val tomorrowKey = "2026-12-08"

        // At 12:00 PM today, 11 AM draw has already finished; 3 PM and 9 PM are still open
        val at1200 = millisOf(2026, 12, 7, 12, 0)
        assertTrue(
            RotatorAssignmentEngine.isDrawBlockedForAssignmentDates(
                draw = draw11,
                startDateKey = todayKey,
                endDateKey = todayKey,
                serverNowMillis = at1200,
                timeZone = tz
            )
        )
        assertFalse(
            RotatorAssignmentEngine.isDrawBlockedForAssignmentDates(
                draw = draw3,
                startDateKey = todayKey,
                endDateKey = todayKey,
                serverNowMillis = at1200,
                timeZone = tz
            )
        )

        val selectableToday = RotatorAssignmentEngine.filterSelectableDrawsForDates(
            boothDraws = allDraws,
            startDateKey = todayKey,
            endDateKey = todayKey,
            serverNowMillis = at1200,
            timeZone = tz
        )
        assertEquals(listOf("draw_3pm", "draw_9pm"), selectableToday.map { it.id })

        // At 22:00 PM today, ALL draws of today are finished -> none selectable for today only
        val at2200 = millisOf(2026, 12, 7, 22, 0)
        val selectableLateToday = RotatorAssignmentEngine.filterSelectableDrawsForDates(
            boothDraws = allDraws,
            startDateKey = todayKey,
            endDateKey = todayKey,
            serverNowMillis = at2200,
            timeZone = tz
        )
        assertTrue(selectableLateToday.isEmpty())

        // For tomorrow, all 3 draws remain selectable even at 22:00 PM today
        val selectableTomorrow = RotatorAssignmentEngine.filterSelectableDrawsForDates(
            boothDraws = allDraws,
            startDateKey = tomorrowKey,
            endDateKey = tomorrowKey,
            serverNowMillis = at2200,
            timeZone = tz
        )
        assertEquals(listOf("draw_11am", "draw_3pm", "draw_9pm"), selectableTomorrow.map { it.id })
    }
}
