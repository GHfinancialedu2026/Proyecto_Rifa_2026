package com.example

import com.example.data.local.FinishedDrawRecordEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.TicketSaleEntity
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.DrawLastFiveSalesAverageCalculator
import com.example.data.repository.PosDraftRecoveryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PosRecoveryAndShiftAverageTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Managua")

    private fun millisFor(year: Int, monthZeroBased: Int, day: Int, hour: Int = 10, minute: Int = 30): Long {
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

    private fun sampleTicket(
        id: String,
        folioUuid: String,
        drawId: String = "draw_11am",
        boothId: String = "booth_1",
        sellerId: String = "seller_1",
        number: String = "15",
        amount: Double = 25.0,
        isDraft: Boolean = true,
        isVoided: Boolean = false,
        payment: PaymentMethod = PaymentMethod.CASH,
        customerId: String? = null,
        customerNameEnc: String = "enc_name",
        customerPhoneEnc: String = "enc_phone",
        isLoyaltyFree: Boolean = false,
        createdAt: Long
    ): TicketSaleEntity = TicketSaleEntity(
        id = id,
        ticketFolioUuid = folioUuid,
        tenantId = "tenant_internal",
        drawId = drawId,
        boothId = boothId,
        sellerId = sellerId,
        customerId = customerId,
        customerNameEnc = customerNameEnc,
        customerPhoneEnc = customerPhoneEnc,
        number = number,
        amount = amount,
        paymentMethod = payment.name,
        qrCodeHash = if (isDraft) "DRAFT-POS-$id" else "QR-$id",
        physicalPrinted = !isDraft,
        isVoided = isVoided,
        isLoyaltyFreeTicket = isLoyaltyFree,
        createdAt = createdAt
    )

    private fun sampleFinishedRecord(
        dayKey: String,
        totalSold: Double,
        drawId: String = "draw_11am",
        drawName: String = "Diaria 11 AM",
        boothId: String = "booth_1",
        sellerId: String = "seller_1"
    ): FinishedDrawRecordEntity = FinishedDrawRecordEntity(
        id = "${drawId}_${boothId}_${sellerId}_$dayKey",
        tenantId = "tenant_internal",
        drawId = drawId,
        drawName = drawName,
        drawColorHex = 0xFF0F766EL,
        cutoffTime = "11:00",
        payoutMultiplier = 70.0,
        raffleName = "Rifa Demo",
        boothId = boothId,
        boothName = "Puesto Central",
        adminId = "admin_1",
        adminName = "Admin Demo",
        sellerId = sellerId,
        sellerName = "Vendedor Demo",
        sellerRole = "SELLER",
        shiftDayKey = dayKey,
        shiftDateMillis = 0L,
        totalSold = totalSold,
        playCount = 10
    )

    @Test
    fun posRecoveryRestoresMostRecentActiveDraftWithMetadataAndCleansExpiredOnes() {
        val todayMs = millisFor(2026, Calendar.DECEMBER, 6, 10, 15)
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(todayMs, tz)
        val yesterdayMs = millisFor(2026, Calendar.DECEMBER, 5, 10, 15)

        val tickets = listOf(
            // Expired draft from yesterday -> should be marked expired
            sampleTicket("t1", "folio_old_day", drawId = "draw_11am", amount = 20.0, createdAt = yesterdayMs),
            // Expired draft from today on a closed draw -> should be marked expired + expiredTodayDrawIds
            sampleTicket("t2", "folio_closed_draw", drawId = "draw_9am", amount = 30.0, createdAt = todayMs - 60_000L),
            // Active recoverable draft (2 lines) with transfer payment & customer
            sampleTicket(
                id = "t3",
                folioUuid = "folio_live",
                drawId = "draw_11am",
                number = "07",
                amount = 15.0,
                payment = PaymentMethod.WALLET,
                customerId = "cli_42",
                customerNameEnc = "enc_maria",
                customerPhoneEnc = "enc_8888",
                isLoyaltyFree = true,
                createdAt = todayMs
            ),
            sampleTicket(
                id = "t4",
                folioUuid = "folio_live",
                drawId = "draw_11am",
                number = "22",
                amount = 35.0,
                payment = PaymentMethod.WALLET,
                customerId = "cli_42",
                customerNameEnc = "enc_maria",
                customerPhoneEnc = "enc_8888",
                isLoyaltyFree = true,
                createdAt = todayMs + 5_000L
            ),
            // Draft belonging to another seller -> must be ignored
            sampleTicket("t5", "folio_other_seller", sellerId = "seller_2", drawId = "draw_11am", amount = 50.0, createdAt = todayMs + 10_000L),
            // Finalized (non-draft) ticket -> must be ignored
            sampleTicket("t6", "folio_finalized", drawId = "draw_11am", amount = 40.0, isDraft = false, createdAt = todayMs + 20_000L)
        )

        val result = PosDraftRecoveryEngine.resolve(
            tickets = tickets,
            sellerId = "seller_1",
            boothId = "booth_1",
            todayDateKey = todayKey,
            openAuthorizedDrawIds = setOf("draw_11am", "draw_3pm"),
            timeZone = tz
        )

        val recovered = result.recoverableDraft
        assertNotNull(recovered)
        assertEquals("folio_live", recovered!!.folioUuid)
        assertEquals("draw_11am", recovered.drawId)
        assertEquals(2, recovered.lines.size)
        assertEquals(50.0, recovered.totalAmount, 0.001)
        assertEquals(PaymentMethod.WALLET, recovered.paymentMethod)
        assertEquals("cli_42", recovered.customerId)
        assertEquals("enc_maria", recovered.customerNameEnc)
        assertEquals("enc_8888", recovered.customerPhoneEnc)
        assertTrue(recovered.isLoyaltyFreeTicket)

        assertTrue("folio_old_day" in result.expiredDraftFolios)
        assertTrue("folio_closed_draw" in result.expiredDraftFolios)
        assertEquals(listOf("draw_9am"), result.expiredTodayDrawIds)
    }

    @Test
    fun posRecoverySkipsManuallyIgnoredFolios() {
        val todayMs = millisFor(2026, Calendar.DECEMBER, 6, 10, 15)
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(todayMs, tz)
        val tickets = listOf(
            sampleTicket("t1", "folio_discarded", drawId = "draw_11am", amount = 10.0, createdAt = todayMs)
        )

        val result = PosDraftRecoveryEngine.resolve(
            tickets = tickets,
            sellerId = "seller_1",
            boothId = "booth_1",
            todayDateKey = todayKey,
            openAuthorizedDrawIds = setOf("draw_11am"),
            timeZone = tz,
            ignoredFolios = setOf("folio_discarded")
        )

        assertNull(result.recoverableDraft)
        assertTrue(result.expiredDraftFolios.isEmpty())
    }

    @Test
    fun lastFiveAverageUsesOnlyMostRecentFiveSalesAndMergesRecordsWithCurrentShift() {
        val records = listOf(
            sampleFinishedRecord("2026-11-30", 100.0), // 7th oldest -> excluded
            sampleFinishedRecord("2026-12-01", 200.0), // 6th oldest -> excluded
            sampleFinishedRecord("2026-12-02", 300.0), // #5
            sampleFinishedRecord("2026-12-03", 400.0), // #4
            // Same day with two sellers/rotators on the same booth -> summed to 500.0 (#3)
            sampleFinishedRecord("2026-12-04", 350.0, sellerId = "seller_1"),
            sampleFinishedRecord("2026-12-04", 150.0, sellerId = "rotator_1"),
            sampleFinishedRecord("2026-12-05", 600.0), // #2
            // Different draw -> excluded
            sampleFinishedRecord("2026-12-05", 9999.0, drawId = "draw_3pm", drawName = "Diaria 3 PM"),
            // Different booth -> excluded
            sampleFinishedRecord("2026-12-05", 8888.0, boothId = "booth_other")
        )
        // Today's freshly finished shift (2026-12-06) = 700.0 (#1), present as tickets before record sync
        val todayTickets = listOf(
            sampleTicket("tk1", "f1", amount = 400.0, isDraft = false, createdAt = millisFor(2026, Calendar.DECEMBER, 6, 9, 0)),
            sampleTicket("tk2", "f2", amount = 300.0, isDraft = false, createdAt = millisFor(2026, Calendar.DECEMBER, 6, 10, 0)),
            // Voided and draft tickets must NOT inflate the average
            sampleTicket("tk3", "f3", amount = 500.0, isDraft = false, isVoided = true, createdAt = millisFor(2026, Calendar.DECEMBER, 6, 10, 5)),
            sampleTicket("tk4", "f4", amount = 500.0, isDraft = true, createdAt = millisFor(2026, Calendar.DECEMBER, 6, 10, 10))
        )

        val avg = DrawLastFiveSalesAverageCalculator.compute(
            drawId = "draw_11am",
            drawName = "Diaria 11 AM",
            boothId = "booth_1",
            sellerId = "seller_1",
            targetDayKey = "2026-12-06",
            currentShiftTotalSold = 700.0,
            finishedDrawRecords = records,
            tickets = todayTickets,
            timeZone = tz,
            windowSize = 5
        )

        // Last 5 sales: 700 + 600 + 500 + 400 + 300 = 2500 / 5 = 500.0
        assertEquals(5, avg.sampleCount)
        assertEquals(500.0, avg.averageAmount, 0.001)
        assertEquals(
            listOf("2026-12-06", "2026-12-05", "2026-12-04", "2026-12-03", "2026-12-02"),
            avg.recentDayTotals.map { it.first }
        )
    }

    @Test
    fun lastFiveAverageDividesByActualCountWhenFewerThanFiveSalesExist() {
        val records = listOf(
            sampleFinishedRecord("2026-12-04", 240.0),
            sampleFinishedRecord("2026-12-05", 360.0)
        )

        val avg = DrawLastFiveSalesAverageCalculator.compute(
            drawId = "draw_11am",
            drawName = "Diaria 11 AM",
            boothId = "booth_1",
            sellerId = "seller_1",
            targetDayKey = "2026-12-06",
            currentShiftTotalSold = 300.0,
            finishedDrawRecords = records,
            tickets = emptyList(),
            timeZone = tz,
            windowSize = 5
        )

        // 3 sales: (300 + 360 + 240) / 3 = 300.0
        assertEquals(3, avg.sampleCount)
        assertEquals(300.0, avg.averageAmount, 0.001)
    }

    @Test
    fun localWinnerDeclarationOnlyAllowsFinalizedLocalDraws() {
        val nowMs = millisFor(2026, Calendar.DECEMBER, 6, 13, 0) // 13:00 local time
        val todayKey = "2026-12-06"
        val yesterdayKey = "2026-12-05"
        val tomorrowKey = "2026-12-07"

        val openAfternoonDraw = com.example.data.local.DrawEntity(
            id = "draw_3pm",
            tenantId = "tenant_internal",
            name = "Diaria 3 PM",
            colorHex = 0xFF1D4ED8L,
            cutoffTime = "15:00",
            isClosed = false,
            isAutoBlocked = false
        )
        val finishedMorningDraw = openAfternoonDraw.copy(
            id = "draw_11am",
            name = "Diaria 11 AM",
            cutoffTime = "11:00"
        )
        val manuallyClosedAfternoonDraw = openAfternoonDraw.copy(isClosed = true)

        // Open draw today before cutoff -> MUST NOT be allowed
        org.junit.Assert.assertFalse(
            DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = openAfternoonDraw,
                targetDateKey = todayKey,
                serverNowMillis = nowMs,
                timeZone = tz
            )
        )
        // Past cutoff today -> allowed
        assertTrue(
            DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = finishedMorningDraw,
                targetDateKey = todayKey,
                serverNowMillis = nowMs,
                timeZone = tz
            )
        )
        // Manually closed today -> allowed
        assertTrue(
            DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = manuallyClosedAfternoonDraw,
                targetDateKey = todayKey,
                serverNowMillis = nowMs,
                timeZone = tz
            )
        )
        // Previous day -> allowed
        assertTrue(
            DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = openAfternoonDraw,
                targetDateKey = yesterdayKey,
                serverNowMillis = nowMs,
                timeZone = tz
            )
        )
        // Future day -> MUST NOT be allowed
        org.junit.Assert.assertFalse(
            DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = finishedMorningDraw,
                targetDateKey = tomorrowKey,
                serverNowMillis = nowMs,
                timeZone = tz
            )
        )
    }
}
