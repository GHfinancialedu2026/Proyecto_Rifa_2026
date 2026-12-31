package com.example

import com.example.data.local.*
import com.example.data.repository.RotatorAssignmentEngine
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RotatorAssignmentEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun millisAt(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private val seller = UserEntity(
        id = "seller_1",
        tenantId = "t1",
        username = "vendedor1",
        fullName = "Carlos Titular",
        role = UserRole.SELLER.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "123456",
        compensationType = CompensationType.FIXED.name,
        dailyWage = 300.0,
        shift1Wage = 100.0,
        shift2Wage = 100.0,
        shift3Wage = 100.0
    )

    private val rotator = UserEntity(
        id = "rot_1",
        tenantId = "t1",
        username = "rotador1",
        fullName = "Ana Rotadora",
        role = UserRole.ROTATOR.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "654321",
        compensationType = CompensationType.FIXED.name,
        dailyWage = 0.0
    )

    private val drawMorning = DrawEntity(
        id = "draw_am",
        tenantId = "t1",
        name = "Mañana",
        cutoffTime = "11:00",
        colorHex = 0xFF00897B,
        payoutMultiplier = 70.0
    )

    private val drawAfternoon = DrawEntity(
        id = "draw_pm",
        tenantId = "t1",
        name = "Tarde",
        cutoffTime = "15:00",
        colorHex = 0xFF1565C0,
        payoutMultiplier = 70.0
    )

    private val booth = BoothEntity(
        id = "booth_1",
        tenantId = "t1",
        adminId = "admin_1",
        name = "Puesto Central",
        location = "Centro",
        assignedSellerId = seller.id,
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "draw_am,draw_pm"
    )

    @Test
    fun generalRule_titularSellerAuthorizedByDefault_rotatorBlockedWithoutManualAssignment() {
        val now = millisAt(2026, 11, 30, 9, 30)
        val today = RotatorAssignmentEngine.dayKeyOf(now, tz)
        val drawsById = mapOf(drawMorning.id to drawMorning, drawAfternoon.id to drawAfternoon)

        val sellerAuth = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = drawMorning,
            targetDateKey = today,
            tenantBooths = listOf(booth),
            assignments = emptyList(),
            drawsById = drawsById,
            serverNowMillis = now,
            timeZone = tz
        )
        assertTrue(sellerAuth.authorized)
        assertEquals(booth.id, sellerAuth.booth?.id)

        val rotatorAuth = RotatorAssignmentEngine.authorizeUserSale(
            user = rotator,
            preferredBooth = booth,
            draw = drawMorning,
            targetDateKey = today,
            tenantBooths = listOf(booth),
            assignments = emptyList(),
            drawsById = drawsById,
            serverNowMillis = now,
            timeZone = tz
        )
        assertFalse(rotatorAuth.authorized)
        assertNotNull(rotatorAuth.denialReason)
    }

    @Test
    fun singleDrawAssignment_rotatorAllowedOnlyOnAssignedDrawAndDate_autoRevertsAfterCutoff() {
        val nowBeforeCutoff = millisAt(2026, 11, 30, 9, 30)
        val today = RotatorAssignmentEngine.dayKeyOf(nowBeforeCutoff, tz)
        val drawsById = mapOf(drawMorning.id to drawMorning, drawAfternoon.id to drawAfternoon)

        val assignment = RotatorBoothAssignmentEntity(
            id = "asg_1",
            tenantId = "t1",
            adminId = "admin_1",
            adminName = "Admin",
            boothId = booth.id,
            boothName = booth.name,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            previousSellerId = seller.id,
            previousSellerName = seller.fullName,
            allDraws = false,
            targetDrawIdsCsv = drawMorning.id,
            targetDrawNames = drawMorning.name,
            startDateKey = today,
            endDateKey = today,
            ratePerDraw = 120.0
        )

        // During validity: Rotator CAN sell Morning, CANNOT sell Afternoon
        assertTrue(
            RotatorAssignmentEngine.authorizeUserSale(
                rotator, booth, drawMorning, today, listOf(booth), listOf(assignment), drawsById, nowBeforeCutoff, tz
            ).authorized
        )
        assertFalse(
            RotatorAssignmentEngine.authorizeUserSale(
                rotator, booth, drawAfternoon, today, listOf(booth), listOf(assignment), drawsById, nowBeforeCutoff, tz
            ).authorized
        )

        // During validity: Titular Seller CANNOT sell covered Morning, CAN still sell Afternoon
        assertFalse(
            RotatorAssignmentEngine.authorizeUserSale(
                seller, booth, drawMorning, today, listOf(booth), listOf(assignment), drawsById, nowBeforeCutoff, tz
            ).authorized
        )
        assertTrue(
            RotatorAssignmentEngine.authorizeUserSale(
                seller, booth, drawAfternoon, today, listOf(booth), listOf(assignment), drawsById, nowBeforeCutoff, tz
            ).authorized
        )

        // After Morning cutoff (11:15): assignment expires automatically -> Rotator loses booth -> Titular Seller keeps booth
        val nowAfterCutoff = millisAt(2026, 11, 30, 11, 15)
        assertTrue(
            RotatorAssignmentEngine.isAssignmentExpired(
                assignment, drawsById, booth.permittedDrawIds, nowAfterCutoff, tz
            )
        )
        val resolvedRotator = RotatorAssignmentEngine.resolveActiveBoothForUser(
            rotator, listOf(booth), listOf(assignment), drawsById, nowAfterCutoff, tz
        )
        assertNull(resolvedRotator.first)
        val resolvedSeller = RotatorAssignmentEngine.resolveActiveBoothForUser(
            seller, listOf(booth), listOf(assignment), drawsById, nowAfterCutoff, tz
        )
        assertEquals(booth.id, resolvedSeller.first?.id)
    }

    @Test
    fun hrCalculation_persistsSellerNonWorkedDeduction_andPaysRotatorStrictlyByDrawsSold() {
        val saleTime = millisAt(2026, 11, 30, 10, 0)
        val afterDay = millisAt(2026, 11, 30, 16, 0)
        val today = RotatorAssignmentEngine.dayKeyOf(saleTime, tz)

        val assignment = RotatorBoothAssignmentEntity(
            id = "asg_all",
            tenantId = "t1",
            adminId = "admin_1",
            adminName = "Admin",
            boothId = booth.id,
            boothName = booth.name,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            previousSellerId = seller.id,
            previousSellerName = seller.fullName,
            allDraws = true,
            targetDrawIdsCsv = "draw_am,draw_pm",
            targetDrawNames = "Todos (Mañana, Tarde)",
            startDateKey = today,
            endDateKey = today,
            ratePerDraw = 150.0
        )

        val shiftAm = SellerNonWorkedShiftEntity(
            id = RotatorAssignmentEngine.shiftRecordId(assignment.id, drawMorning.id, today),
            tenantId = "t1",
            assignmentId = assignment.id,
            adminId = "admin_1",
            boothId = booth.id,
            boothName = booth.name,
            sellerId = seller.id,
            sellerName = seller.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            drawId = drawMorning.id,
            drawName = drawMorning.name,
            cutoffTime = drawMorning.cutoffTime,
            shiftDateKey = today,
            shiftDateMillis = RotatorAssignmentEngine.startOfDayMillisForKey(today, tz),
            sellerShiftWageDeduction = RotatorAssignmentEngine.computeSellerShiftWageDeduction(seller, 0, 2),
            rotatorRatePerDraw = 150.0
        )
        val shiftPm = shiftAm.copy(
            id = RotatorAssignmentEngine.shiftRecordId(assignment.id, drawAfternoon.id, today),
            drawId = drawAfternoon.id,
            drawName = drawAfternoon.name,
            cutoffTime = drawAfternoon.cutoffTime,
            sellerShiftWageDeduction = RotatorAssignmentEngine.computeSellerShiftWageDeduction(seller, 1, 2)
        )

        // Rotator only sold tickets in Morning draw (0 sales in Afternoon draw)
        val morningTicket = TicketSaleEntity(
            id = "tk_1",
            tenantId = "t1",
            ticketFolioUuid = "folio_1",
            drawId = drawMorning.id,
            boothId = booth.id,
            sellerId = rotator.id,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "15",
            amount = 50.0,
            currency = CurrencyCode.NIO.name,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-TEST1",
            physicalPrinted = true,
            createdAt = saleTime
        )

        val eval = RotatorAssignmentEngine.evaluateLifecycleAndSales(
            assignments = listOf(assignment),
            existingShifts = listOf(shiftAm, shiftPm),
            booths = listOf(booth),
            draws = listOf(drawMorning, drawAfternoon),
            users = listOf(seller, rotator),
            tickets = listOf(morningTicket),
            serverNowMillis = afterDay,
            timeZone = tz
        )

        // Assignment auto-completed after both draws finished
        assertEquals(1, eval.expiredAssignmentsToComplete.size)
        assertEquals(RotatorBoothAssignmentEntity.STATUS_COMPLETED, eval.expiredAssignmentsToComplete.first().status)

        // Morning shift covered with earnings = 150.0; Afternoon shift expired with 0 sales = 0.0
        val updatedAm = eval.updatedShifts.first { it.drawId == drawMorning.id }
        val updatedPm = eval.updatedShifts.first { it.drawId == drawAfternoon.id }
        assertEquals(SellerNonWorkedShiftEntity.STATUS_COVERED, updatedAm.status)
        assertTrue(updatedAm.rotatorSoldInDraw)
        assertEquals(150.0, updatedAm.rotatorEarnedAmount, 0.01)

        assertEquals(SellerNonWorkedShiftEntity.STATUS_EXPIRED_NO_SALES, updatedPm.status)
        assertFalse(updatedPm.rotatorSoldInDraw)
        assertEquals(0.0, updatedPm.rotatorEarnedAmount, 0.01)

        // Rotator summary pays strictly for 1 draw sold (150.0), NOT 2
        val rotSum = RotatorAssignmentEngine.buildRotatorSummary(
            rotator = rotator,
            assignments = eval.expiredAssignmentsToComplete,
            shifts = eval.updatedShifts,
            tickets = listOf(morningTicket),
            drawsById = mapOf(drawMorning.id to drawMorning, drawAfternoon.id to drawAfternoon),
            boothsById = mapOf(booth.id to booth),
            serverNowMillis = afterDay,
            timeZone = tz
        )
        assertEquals(1, rotSum.drawsSoldCount)
        assertEquals(150.0, rotSum.totalEarnedByDrawsSold, 0.01)

        // Titular seller non-worked summary deducts both shifts (100 + 100 = 200)
        val sellerSum = RotatorAssignmentEngine.buildSellerNonWorkedSummary(seller, eval.updatedShifts)
        assertEquals(2, sellerSum.nonWorkedShiftsCount)
        assertEquals(200.0, sellerSum.totalWageDeduction, 0.01)
    }

    @Test
    fun sellerDeniedSellingAndDeletingTicketsForRotatorAssignedDrawEvenWhenEarlierDrawIsActive() {
        val nowMorning = millisAt(2026, 5, 10, 9, 30) // 09:30 AM: Mañana (11:00) is nearest active draw
        val drawsById = mapOf(drawMorning.id to drawMorning, drawAfternoon.id to drawAfternoon)
        val afternoonAssignment = RotatorBoothAssignmentEntity(
            id = "asg_pm_only",
            tenantId = "t1",
            adminId = "admin_1",
            adminName = "Admin",
            boothId = booth.id,
            boothName = booth.name,
            previousSellerId = seller.id,
            previousSellerName = seller.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            allDraws = false,
            targetDrawIdsCsv = drawAfternoon.id,
            targetDrawNames = drawAfternoon.name,
            startDateKey = "2026-05-10",
            endDateKey = "2026-05-10",
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE
        )

        // At 09:30 AM, nearest draw is Morning (NOT assigned to rotator) -> current-hour lock is null
        val nowLock = RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = seller,
            booth = booth,
            assignments = listOf(afternoonAssignment),
            draws = listOf(drawMorning, drawAfternoon),
            serverNowMillis = nowMorning,
            timeZone = tz
        )
        assertNull("Morning draw is not covered, so global current-hour lock should be null", nowLock)

        // Seller CAN still sell and delete in Morning draw
        val morningAuth = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = drawMorning,
            targetDateKey = "2026-05-10",
            tenantBooths = listOf(booth),
            assignments = listOf(afternoonAssignment),
            drawsById = drawsById,
            serverNowMillis = nowMorning,
            timeZone = tz
        )
        assertTrue("Seller must be allowed to sell in non-assigned Morning draw", morningAuth.authorized)
        assertNull(
            RotatorAssignmentEngine.findSellerDrawDenialByRotator(
                seller = seller,
                boothId = booth.id,
                boothName = booth.name,
                boothPermittedDrawIds = booth.permittedDrawIds,
                drawId = drawMorning.id,
                drawName = drawMorning.name,
                targetDateKey = "2026-05-10",
                assignments = listOf(afternoonAssignment),
                drawsById = drawsById,
                serverNowMillis = nowMorning,
                timeZone = tz
            )
        )

        // Seller is STRICTLY DENIED from selling AND deleting tickets in Afternoon draw (assigned to rotator)
        val afternoonAuth = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = drawAfternoon,
            targetDateKey = "2026-05-10",
            tenantBooths = listOf(booth),
            assignments = listOf(afternoonAssignment),
            drawsById = drawsById,
            serverNowMillis = nowMorning,
            timeZone = tz
        )
        assertFalse("Seller must be denied selling in Afternoon draw assigned to rotator", afternoonAuth.authorized)
        assertTrue(afternoonAuth.denialReason.orEmpty().contains("Ana Rotadora"))

        val deleteDenial = RotatorAssignmentEngine.findSellerDrawDenialByRotator(
            seller = seller,
            boothId = booth.id,
            boothName = booth.name,
            boothPermittedDrawIds = booth.permittedDrawIds,
            drawId = drawAfternoon.id,
            drawName = drawAfternoon.name,
            targetDateKey = "2026-05-10",
            assignments = listOf(afternoonAssignment),
            drawsById = drawsById,
            serverNowMillis = nowMorning,
            timeZone = tz
        )
        assertNotNull("Seller must be denied deleting tickets in Afternoon draw assigned to rotator", deleteDenial)
        assertTrue(deleteDenial!!.message.contains("vender ni eliminar"))

        // Rotator itself is NOT blocked by findSellerDrawDenialByRotator
        assertNull(
            RotatorAssignmentEngine.findSellerDrawDenialByRotator(
                seller = rotator,
                boothId = booth.id,
                boothName = booth.name,
                boothPermittedDrawIds = booth.permittedDrawIds,
                drawId = drawAfternoon.id,
                drawName = drawAfternoon.name,
                targetDateKey = "2026-05-10",
                assignments = listOf(afternoonAssignment),
                drawsById = drawsById,
                serverNowMillis = nowMorning,
                timeZone = tz
            )
        )
    }
}

