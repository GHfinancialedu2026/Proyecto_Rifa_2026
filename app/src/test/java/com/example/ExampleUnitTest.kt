package com.example

import com.example.data.local.CurrencyCode
import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.TicketSaleEntity
import com.example.data.repository.CartLineItem
import com.example.data.repository.RestrictedNumberValidator
import com.example.security.SecurityConstants
import com.example.ui.components.PosKeypadInputReducer
import com.example.ui.screens.DoubleSwipeUpTracker
import com.example.ui.screens.SellerMatrixAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    private fun restrictedRule(num: String) = NumberRuleEntity(
        drawId = "draw_1",
        tenantId = "tenant_internal",
        number = num,
        isRestricted = true
    )

    @Test
    fun officialCurrencyIsExclusivelyCordobas() {
        assertEquals(1, CurrencyCode.entries.size)
        assertEquals(CurrencyCode.NIO, CurrencyCode.entries.single())
        assertEquals("C$", CurrencyCode.NIO.symbol)
    }

    @Test
    fun restrictedValidatorBlocksStandaloneAndEnforcesPermittedFirst() {
        val rules = mapOf("07" to restrictedRule("07"))

        val standalone = RestrictedNumberValidator.validateCart(
            cart = listOf(CartLineItem("07", 10.0)),
            rulesMap = rules
        )
        assertFalse(standalone.isValid)

        val restrictedFirst = RestrictedNumberValidator.validateCart(
            cart = listOf(CartLineItem("07", 10.0), CartLineItem("15", 10.0)),
            rulesMap = rules
        )
        assertFalse(restrictedFirst.isValid)

        val validRule0 = RestrictedNumberValidator.validateCart(
            cart = listOf(CartLineItem("15", 10.0), CartLineItem("07", 10.0)),
            rulesMap = rules
        )
        assertTrue(validRule0.isValid)
    }

    @Test
    fun restrictedValidatorEnforcesRule1AndRule5() {
        val rules = mapOf(
            "07" to restrictedRule("07"),
            "14" to restrictedRule("14")
        )

        // Rule (1): 1 restricted > 10 requires >= 2 permitted EACH >= restricted
        val rule1Fail = RestrictedNumberValidator.validateCart(
            cart = listOf(CartLineItem("20", 15.0), CartLineItem("21", 10.0), CartLineItem("07", 15.0)),
            rulesMap = rules
        )
        assertFalse(rule1Fail.isValid)

        val rule1Pass = RestrictedNumberValidator.validateCart(
            cart = listOf(CartLineItem("20", 15.0), CartLineItem("21", 20.0), CartLineItem("07", 15.0)),
            rulesMap = rules
        )
        assertTrue(rule1Pass.isValid)

        // Rule (5): 5-number variant: 3 permitted + 2 restricted capped <= 26
        val rule5Pass = RestrictedNumberValidator.validateCart(
            cart = listOf(
                CartLineItem("30", 5.0),
                CartLineItem("31", 5.0),
                CartLineItem("32", 5.0),
                CartLineItem("07", 13.0),
                CartLineItem("14", 13.0)
            ),
            rulesMap = rules
        )
        assertTrue(rule5Pass.isValid)
    }

    @Test
    fun posNumericKeypadReducerHandlesRangesMultiNumbersAndAmounts() {
        var num = ""
        num = PosKeypadInputReducer.appendToNumber(num, "-") // leading separator ignored
        assertEquals("", num)
        num = PosKeypadInputReducer.appendToNumber(num, "1")
        num = PosKeypadInputReducer.appendToNumber(num, "0")
        num = PosKeypadInputReducer.appendToNumber(num, "-")
        num = PosKeypadInputReducer.appendToNumber(num, "-") // duplicate separator ignored
        num = PosKeypadInputReducer.appendToNumber(num, "1")
        num = PosKeypadInputReducer.appendToNumber(num, "2")
        assertEquals("10-12", num)
        assertEquals(listOf("10", "11", "12"), RestrictedNumberValidator.parseQuickEntryNumbers(num))

        num = PosKeypadInputReducer.backspace(num)
        assertEquals("10-1", num)

        var amt = ""
        amt = PosKeypadInputReducer.appendToAmount(amt, "2")
        amt = PosKeypadInputReducer.appendToAmount(amt, "5")
        amt = PosKeypadInputReducer.appendToAmount(amt, ".")
        amt = PosKeypadInputReducer.appendToAmount(amt, ".") // duplicate decimal ignored
        amt = PosKeypadInputReducer.appendToAmount(amt, "5")
        assertEquals("25.5", amt)
    }

    @Test
    fun posNumericKeypadTwoDigitAndRangeModeRules() {
        // Range disabled (default): strictly 2 digits max, no separators, auto-selects Amount on 2nd digit
        var num = ""
        num = PosKeypadInputReducer.appendToNumber(num, "-", rangeModeEnabled = false)
        assertEquals("", num)

        val step1 = PosKeypadInputReducer.appendToNumber(num, "2", rangeModeEnabled = false)
        assertEquals("2", step1)
        assertFalse(PosKeypadInputReducer.shouldAutoSelectAmountAfterNumberEntry(num, step1, rangeModeEnabled = false))

        val stepDash = PosKeypadInputReducer.appendToNumber(step1, "-", rangeModeEnabled = false)
        assertEquals("2", stepDash)

        val step2 = PosKeypadInputReducer.appendToNumber(step1, "7", rangeModeEnabled = false)
        assertEquals("27", step2)
        assertTrue(PosKeypadInputReducer.shouldAutoSelectAmountAfterNumberEntry(step1, step2, rangeModeEnabled = false))

        // Extra digits beyond 2 are ignored when range mode is disabled
        val step3 = PosKeypadInputReducer.appendToNumber(step2, "9", rangeModeEnabled = false)
        assertEquals("27", step3)
        assertFalse(PosKeypadInputReducer.shouldAutoSelectAmountAfterNumberEntry(step2, step3, rangeModeEnabled = false))

        // Pressing "00" on empty fills 2 digits and auto-advances to Amount
        val doubleZero = PosKeypadInputReducer.appendToNumber("", "00", rangeModeEnabled = false)
        assertEquals("00", doubleZero)
        assertTrue(PosKeypadInputReducer.shouldAutoSelectAmountAfterNumberEntry("", doubleZero, rangeModeEnabled = false))

        // Range enabled: allows "00-99" without prematurely switching to Amount after 2 digits
        val rangeStart = PosKeypadInputReducer.appendToNumber("", "00", rangeModeEnabled = true)
        assertEquals("00", rangeStart)
        assertFalse(PosKeypadInputReducer.shouldAutoSelectAmountAfterNumberEntry("", rangeStart, rangeModeEnabled = true))
        val rangeMid = PosKeypadInputReducer.appendToNumber(rangeStart, "-", rangeModeEnabled = true)
        val rangeFull = PosKeypadInputReducer.appendToNumber(
            PosKeypadInputReducer.appendToNumber(rangeMid, "9", rangeModeEnabled = true),
            "9",
            rangeModeEnabled = true
        )
        assertEquals("00-99", rangeFull)
        assertEquals(100, RestrictedNumberValidator.parseQuickEntryNumbers(rangeFull).size)

        // Disabling range mode sanitizes any partial range down to 2 digits
        assertEquals("10", PosKeypadInputReducer.sanitizeNumberForMode("10-15", rangeModeEnabled = false))
    }

    @Test
    fun fiveDayRiskAutoRestrictEngineSelectsTopThreePerInternalDraw() {
        val tz = java.util.TimeZone.getTimeZone("America/Managua")
        val dayCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 10, 8, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayMs = dayCal.timeInMillis

        val morningDraw = DrawEntity(
            id = "draw_morning",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Mañana",
            cutoffTime = "11:00",
            colorHex = 0xFF1565C0L,
            payoutMultiplier = 80.0
        )
        val afternoonDraw = DrawEntity(
            id = "draw_afternoon",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Tarde",
            cutoffTime = "15:00",
            colorHex = 0xFF2E7D32L,
            payoutMultiplier = 80.0
        )
        val externalDraw = DrawEntity(
            id = "draw_ext",
            tenantId = "TENANT_EXTERNAL_01",
            name = "Externo",
            cutoffTime = "11:00",
            colorHex = 0xFF6A1B9AL,
            payoutMultiplier = 80.0
        )

        fun tsDaysAgo(daysAgo: Int, hour: Int): Long {
            return java.util.Calendar.getInstance(tz).apply {
                timeInMillis = todayMs
                add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                set(java.util.Calendar.HOUR_OF_DAY, hour)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun sale(
            drawId: String,
            boothId: String,
            number: String,
            amount: Double,
            createdAt: Long,
            tenantId: String = SecurityConstants.TENANT_INTERNAL,
            isVoided: Boolean = false,
            qrCodeHash: String = "QR-OK"
        ) = TicketSaleEntity(
            tenantId = tenantId,
            drawId = drawId,
            boothId = boothId,
            sellerId = "seller_1",
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = qrCodeHash,
            physicalPrinted = true,
            isVoided = isVoided,
            createdAt = createdAt
        )

        val tickets = mutableListOf<TicketSaleEntity>()
        // Morning draw across 2 internal booths over all 5 prior days (daysAgo = 1..5):
        // - "10": booth1 C$10 + booth2 C$10 = C$20/day -> prize 1,600/day -> avg 1,600 (Rank #2)
        // - "25": booth1 C$30/day -> prize 2,400/day -> avg 2,400 (Rank #1)
        // - "07": booth1 C$15/day -> prize 1,200/day -> avg 1,200 (Rank #3)
        // - "42": booth1 C$5/day  -> prize 400/day   -> avg 400   (Rank #4 - NOT in Top 3)
        for (d in 1..5) {
            val tMorning = tsDaysAgo(d, 10)
            tickets += sale("draw_morning", "b1", "10", 10.0, tMorning)
            tickets += sale("draw_morning", "b2", "10", 10.0, tMorning)
            tickets += sale("draw_morning", "b1", "25", 30.0, tMorning)
            tickets += sale("draw_morning", "b1", "07", 15.0, tMorning)
            tickets += sale("draw_morning", "b1", "42", 5.0, tMorning)
        }
        // "99": HUGE prize (C$500/day = 40,000 prize) but ONLY in 4 of the 5 matrices -> MUST NOT qualify
        for (d in 1..4) {
            tickets += sale("draw_morning", "b1", "99", 500.0, tsDaysAgo(d, 10))
        }
        // Voided ticket on day 5 for "99" must be ignored
        tickets += sale("draw_morning", "b1", "99", 500.0, tsDaysAgo(5, 10), isVoided = true)
        // Unfinalized POS draft on day 5 for "99" must be ignored
        tickets += sale("draw_morning", "b1", "99", 500.0, tsDaysAgo(5, 10), qrCodeHash = "${TicketSaleEntity.POS_DRAFT_QR_PREFIX}123")
        // Ticket 6 days ago (outside 5-day window) for "99" must be ignored
        tickets += sale("draw_morning", "b1", "99", 500.0, tsDaysAgo(6, 10))
        // External tenant ticket must be ignored
        for (d in 1..5) {
            tickets += sale("draw_ext", "b_ext", "88", 100.0, tsDaysAgo(d, 10), tenantId = "TENANT_EXTERNAL_01")
        }
        // Afternoon draw: only "55" appears in all 5 matrices -> only "55" restricted in Afternoon
        for (d in 1..5) {
            tickets += sale("draw_afternoon", "b1", "55", 12.0, tsDaysAgo(d, 14))
        }

        val evaluations = com.example.data.repository.FiveDayRiskAutoRestrictEngine.evaluateInternalDraws(
            draws = listOf(morningDraw, afternoonDraw, externalDraw),
            tickets = tickets,
            serverNowMillis = todayMs,
            timeZone = tz
        )

        // Only the 2 internal draws are evaluated
        assertEquals(2, evaluations.size)
        val morningEval = evaluations.first { it.drawId == "draw_morning" }
        assertEquals(5, morningEval.dailyMatrices.size)
        // Strictly Top 2 highest 5-day average-prize numbers ("07" is #3 and must NOT be auto-restricted)
        assertEquals(listOf("25", "10"), morningEval.topTwoAutoRestricted.map { it.number })
        assertEquals(2400.0, morningEval.topTwoAutoRestricted[0].averagePrize5Days, 0.001)
        assertEquals(1600.0, morningEval.topTwoAutoRestricted[1].averagePrize5Days, 0.001)
        assertFalse(morningEval.qualifyingStats.any { it.number == "99" })

        val afternoonEval = evaluations.first { it.drawId == "draw_afternoon" }
        assertEquals(listOf("55"), afternoonEval.topTwoAutoRestricted.map { it.number })
        assertEquals(960.0, afternoonEval.topTwoAutoRestricted[0].averagePrize5Days, 0.001)

        // Scenario A: Yesterday's 2 system numbers ("07", "42") replaced by today's Top 2 ("25", "10");
        // Owner's manual restricted number ("88") is strictly preserved!
        val existingRulesA = listOf(
            NumberRuleEntity("draw_morning", SecurityConstants.TENANT_INTERNAL, "07", true, null, NumberRuleEntity.SOURCE_SYSTEM),
            NumberRuleEntity("draw_morning", SecurityConstants.TENANT_INTERNAL, "42", true, null, NumberRuleEntity.SOURCE_SYSTEM),
            NumberRuleEntity("draw_morning", SecurityConstants.TENANT_INTERNAL, "88", true, 250.0, NumberRuleEntity.SOURCE_OWNER)
        )
        val recA = com.example.data.repository.FiveDayRiskAutoRestrictEngine.reconcileDailyRulesForDraw(
            evaluation = morningEval,
            existingDrawRules = existingRulesA,
            previousAutoNumbers = setOf("07", "42")
        )
        assertEquals(listOf("07", "42"), recA.revertedToNormalNumbers)
        assertEquals(listOf("25", "10"), recA.activeSystemAutoNumbers)
        assertEquals(listOf("88"), recA.preservedOwnerNumbers)
        val upsertsByNumA = recA.rulesToUpsert.associateBy { it.number }
        assertFalse(upsertsByNumA["07"]!!.isRestricted)
        assertEquals(NumberRuleEntity.SOURCE_NONE, upsertsByNumA["07"]!!.restrictionSource)
        assertFalse(upsertsByNumA["42"]!!.isRestricted)
        assertEquals(NumberRuleEntity.SOURCE_NONE, upsertsByNumA["42"]!!.restrictionSource)
        assertTrue(upsertsByNumA["25"]!!.isSystemAutoRestricted)
        assertEquals("Sistema", upsertsByNumA["25"]!!.restrictionOriginLabelEs)
        assertTrue(upsertsByNumA["10"]!!.isSystemAutoRestricted)
        assertFalse("88" in upsertsByNumA) // Owner rule untouched

        // Scenario B: Owner already restricted #1 ("25"); system must preserve Owner origin on "25",
        // revert yesterday's system numbers ("07", "42"), and restrict "10" as SYSTEM (never > 2 system)
        val existingRulesB = listOf(
            NumberRuleEntity("draw_morning", SecurityConstants.TENANT_INTERNAL, "25", true, null, NumberRuleEntity.SOURCE_OWNER),
            NumberRuleEntity("draw_morning", SecurityConstants.TENANT_INTERNAL, "07", true, null, NumberRuleEntity.SOURCE_SYSTEM),
            NumberRuleEntity("draw_morning", SecurityConstants.TENANT_INTERNAL, "42", true, null, NumberRuleEntity.SOURCE_SYSTEM)
        )
        val recB = com.example.data.repository.FiveDayRiskAutoRestrictEngine.reconcileDailyRulesForDraw(
            evaluation = morningEval,
            existingDrawRules = existingRulesB,
            previousAutoNumbers = setOf("07", "42")
        )
        assertEquals(listOf("07", "42"), recB.revertedToNormalNumbers)
        assertEquals(listOf("10"), recB.activeSystemAutoNumbers)
        assertEquals(listOf("25"), recB.preservedOwnerNumbers)
        assertFalse(recB.rulesToUpsert.any { it.number == "25" }) // Owner's "25" stays OWNER

        // Pair serialization round-trip
        val pairs = setOf("draw_morning" to "25", "draw_morning" to "10", "draw_afternoon" to "55")
        val encoded = com.example.data.repository.FiveDayRiskAutoRestrictEngine.encodeAutoRestrictedPairs(pairs)
        assertEquals(pairs, com.example.data.repository.FiveDayRiskAutoRestrictEngine.decodeAutoRestrictedPairs(encoded))
    }

    @Test
    fun doubleSwipeUpTrackerTriggersOnlyOnThreeRapidSwipesWithinWindow() {
        val tracker = DoubleSwipeUpTracker(
            requiredSwipes = 3,
            windowMs = 650L,
            totalSequenceWindowMs = 1200L,
            debounceMs = 70L
        )

        val first = tracker.registerSwipeUp(1000L)
        assertEquals(1, first.swipeCount)
        assertFalse(first.triggered)

        // Too soon (debounced duplicate event within 70ms)
        val debounced = tracker.registerSwipeUp(1040L)
        assertEquals(1, debounced.swipeCount)
        assertFalse(debounced.triggered)

        // Second rapid swipe does NOT trigger (must require 3 rapid swipes)
        val second = tracker.registerSwipeUp(1400L)
        assertEquals(2, second.swipeCount)
        assertFalse(second.triggered)

        // Third rapid swipe within both step window and total window -> triggers & resets
        val third = tracker.registerSwipeUp(1850L)
        assertTrue(third.triggered)
        assertEquals(0, third.swipeCount)

        // Expired inter-swipe gap (> 650ms) resets back to 1 instead of accumulating
        tracker.registerSwipeUp(5000L)
        val expiredStep = tracker.registerSwipeUp(5800L)
        assertFalse(expiredStep.triggered)
        assertEquals(1, expiredStep.swipeCount)

        // Exceeding totalSequenceWindowMs (> 1200ms from 1st to 3rd) prevents triggering
        tracker.reset()
        tracker.registerSwipeUp(10000L)
        val mid = tracker.registerSwipeUp(10620L)
        assertEquals(2, mid.swipeCount)
        assertFalse(mid.triggered)
        val tooSlowTotal = tracker.registerSwipeUp(11240L)
        assertFalse(tooSlowTotal.triggered)
        assertEquals(2, tooSlowTotal.swipeCount)
    }

    @Test
    fun sellerMatrixAggregatorIsolatesOwnNonVoidedTicketsPerDraw() {
        fun sampleTicket(
            drawId: String,
            boothId: String,
            sellerId: String,
            number: String,
            amount: Double,
            qr: String,
            isVoided: Boolean = false
        ) = TicketSaleEntity(
            tenantId = "t1",
            drawId = drawId,
            boothId = boothId,
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = qr,
            physicalPrinted = false,
            isVoided = isVoided
        )

        val tickets = listOf(
            sampleTicket("draw_am", "b1", "seller_1", "07", 20.0, "QR1"),
            sampleTicket("draw_am", "b1", "seller_1", "07", 15.0, "QR2"),
            sampleTicket("draw_am", "b1", "seller_1", "07", 50.0, "QR3", isVoided = true),
            sampleTicket("draw_am", "b2", "seller_2", "07", 999.0, "QR4"),
            sampleTicket("draw_pm", "b1", "seller_1", "07", 100.0, "QR5")
        )

        val map = SellerMatrixAggregator.aggregateForSellerAndDraw(
            tickets = tickets,
            sellerId = "seller_1",
            drawId = "draw_am",
            payoutMultiplier = 80.0
        )
        assertEquals(1, map.size)
        assertEquals(35.0, map["07"]!!.totalAmount, 0.001)
        assertEquals(2800.0, map["07"]!!.totalEquivalentPrize, 0.001)
        assertEquals(2, map["07"]!!.playCount)

        val customMultMap = SellerMatrixAggregator.aggregateForSellerAndDraw(
            tickets = tickets,
            sellerId = "seller_1",
            drawId = "draw_am",
            payoutMultiplier = 75.0
        )
        assertEquals(2625.0, customMultMap["07"]!!.totalEquivalentPrize, 0.001)
    }

    @Test
    fun drawCountdownUsesServerTimeAndCutoffAccurately() {
        val draw = com.example.data.local.DrawEntity(
            id = "d_11am",
            tenantId = "t1",
            name = "Diaria 11:00 AM",
            cutoffTime = "11:00",
            colorHex = 0xFF0F6B7A
        )
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 14)
            set(java.util.Calendar.SECOND, 22)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val serverNow = cal.timeInMillis
        val remainingMs = RestrictedNumberValidator.remainingMillisUntilCutoff(draw, serverNow)!!
        assertEquals("01:45:38", RestrictedNumberValidator.formatCountdownHms(remainingMs))
        assertEquals("09:14:22", RestrictedNumberValidator.formatClockHms(serverNow))
        assertEquals(
            com.example.data.repository.DrawLiveStatus.ACTIVE,
            RestrictedNumberValidator.computeDrawLiveStatus(draw, serverNow)
        )

        // Past cutoff returns 00:00:00 and CLOSED status
        val afterCutoffCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 11)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 5)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val expiredMs = RestrictedNumberValidator.remainingMillisUntilCutoff(draw, afterCutoffCal.timeInMillis)!!
        assertEquals("00:00:00", RestrictedNumberValidator.formatCountdownHms(expiredMs))
        assertEquals(
            com.example.data.repository.DrawLiveStatus.CLOSED,
            RestrictedNumberValidator.computeDrawLiveStatus(draw, afterCutoffCal.timeInMillis)
        )

        // Monotonic server clock ignores local wall-clock drift once synced
        val clock = com.example.data.repository.ServerClockState(
            anchorServerMillis = 1_700_000_000_000L,
            anchorElapsedRealtimeMs = 50_000L,
            offsetMillis = 0L,
            isSyncedWithServer = true
        )
        assertEquals(1_700_000_010_000L, clock.currentServerMillis(nowSystemMillis = 999L, nowElapsedRealtimeMs = 60_000L))

        // Cutoff verification supports 12h AM/PM and skips expired draws
        val drawPm = draw.copy(id = "d_3pm", name = "Tarde 3:00 PM", cutoffTime = "3:00 PM")
        val middayCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 12)
            set(java.util.Calendar.MINUTE, 30)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertFalse(RestrictedNumberValidator.isDrawSellingOpen(draw, middayCal.timeInMillis))
        assertTrue(RestrictedNumberValidator.isDrawSellingOpen(drawPm, middayCal.timeInMillis))
        assertEquals(
            "d_3pm",
            RestrictedNumberValidator.selectNearestClosingActiveDraw(listOf(draw, drawPm), middayCal.timeInMillis)?.id
        )
    }

    @Test
    fun sharedMatrixAggregatorComputesEquivalentPrizePerDrawAndConsolidated() {
        val draw80 = com.example.data.local.DrawEntity(
            id = "d_80",
            tenantId = "t1",
            name = "Diaria 11 AM",
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            colorHex = 0xFF0F6B7A
        )
        val draw70 = com.example.data.local.DrawEntity(
            id = "d_70",
            tenantId = "t1",
            name = "Tarde 3 PM",
            cutoffTime = "15:00",
            payoutMultiplier = 70.0,
            colorHex = 0xFFC9962B
        )
        val drawsById = mapOf(draw80.id to draw80, draw70.id to draw70)

        fun ticket(drawId: String, number: String, amount: Double, qr: String, voided: Boolean = false) =
            TicketSaleEntity(
                tenantId = "t1",
                drawId = drawId,
                boothId = "b1",
                sellerId = "s1",
                customerNameEnc = "",
                customerPhoneEnc = "",
                number = number,
                amount = amount,
                paymentMethod = "CASH",
                qrCodeHash = qr,
                physicalPrinted = false,
                isVoided = voided
            )

        val tickets = listOf(
            ticket("d_80", "7", 25.0, "Q1"),
            ticket("d_80", "07", 15.0, "Q2"),
            ticket("d_80", "07", 100.0, "Q3", voided = true), // excluded
            ticket("d_70", "07", 20.0, "Q4"),
            ticket("d_70", "42", 10.0, "Q5")
        )

        val singleDraw = com.example.ui.components.NumberMatrixAggregator.aggregateForDraw(
            tickets = tickets,
            drawId = "d_80",
            payoutMultiplier = draw80.payoutMultiplier
        )
        assertEquals(1, singleDraw.size)
        assertEquals(40.0, singleDraw["07"]!!.totalAmount, 0.001)
        assertEquals(3200.0, singleDraw["07"]!!.totalEquivalentPrize, 0.001)
        assertEquals(2, singleDraw["07"]!!.playCount)

        // Consolidated across draws: #07 = (40 * 80) + (20 * 70) = 3200 + 1400 = 4600; #42 = 10 * 70 = 700
        val consolidated = com.example.ui.components.NumberMatrixAggregator.aggregateAcrossDraws(
            tickets = tickets,
            drawsById = drawsById,
            drawIdFilter = null
        )
        assertEquals(2, consolidated.size)
        assertEquals(60.0, consolidated["07"]!!.totalAmount, 0.001)
        assertEquals(4600.0, consolidated["07"]!!.totalEquivalentPrize, 0.001)
        assertEquals(700.0, consolidated["42"]!!.totalEquivalentPrize, 0.001)

        // Compact prize formatting (legacy helper)
        assertEquals("800", com.example.ui.components.NumberMatrixAggregator.formatCompactPrize(800.0))
        assertEquals("3.2k", com.example.ui.components.NumberMatrixAggregator.formatCompactPrize(3200.0))
        assertEquals("1.5M", com.example.ui.components.NumberMatrixAggregator.formatCompactPrize(1_500_000.0))

        // Full numeric prize formatting for Matrix cells (no 'k' or 'M' abbreviation)
        assertEquals("800", com.example.ui.components.NumberMatrixAggregator.formatFullPrize(800.0))
        assertEquals("3200", com.example.ui.components.NumberMatrixAggregator.formatFullPrize(3200.0))
        assertEquals("15000", com.example.ui.components.NumberMatrixAggregator.formatFullPrize(15_000.0))
        assertEquals("1500000", com.example.ui.components.NumberMatrixAggregator.formatFullPrize(1_500_000.0))
        val sp4 = com.example.ui.components.NumberMatrixAggregator.computeFullPrizeFontSizeSp(4, 32f, 34f)
        val sp6 = com.example.ui.components.NumberMatrixAggregator.computeFullPrizeFontSizeSp(6, 32f, 34f)
        assertTrue(sp4 > sp6 && sp6 >= 5.0f)
    }

    @Test
    fun sellerFinishedDrawsEngineExcludesActiveDrawsAndFiltersByDateAndType() {
        val tz = java.util.TimeZone.getDefault()
        // Server time: 2026-11-26 14:00:00
        val nowCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val serverNow = nowCal.timeInMillis
        val twoDaysAgo = serverNow - 2L * 86_400_000L

        val closedMorningDraw = com.example.data.local.DrawEntity(
            id = "draw_am_01",
            tenantId = "t1",
            name = "Sorteo Mañana",
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            winningNumber = "07",
            isClosed = true,
            colorHex = 0xFF0F6B7A
        )
        val activeAfternoonDraw = com.example.data.local.DrawEntity(
            id = "draw_pm_02",
            tenantId = "t1",
            name = "Sorteo Tarde",
            cutoffTime = "18:00", // still active at 14:00
            payoutMultiplier = 75.0,
            winningNumber = null,
            isClosed = false,
            colorHex = 0xFFC9962B
        )
        val draws = listOf(closedMorningDraw, activeAfternoonDraw)

        fun ticket(
            drawId: String,
            boothId: String,
            number: String,
            amount: Double,
            shiftState: com.example.data.local.ShiftAccountingState,
            createdAt: Long,
            qr: String,
            voided: Boolean = false
        ) = TicketSaleEntity(
            tenantId = "t1",
            drawId = drawId,
            boothId = boothId,
            sellerId = "s1",
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = qr,
            physicalPrinted = false,
            shiftState = shiftState.name,
            isVoided = voided,
            createdAt = createdAt
        )

        val tickets = listOf(
            // Booth B1 - today closed morning draw (PENDING collection by admin)
            ticket("draw_am_01", "booth_1", "07", 20.0, com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE, serverNow - 4L * 3600_000L, "Q1"),
            ticket("draw_am_01", "booth_1", "15", 30.0, com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE, serverNow - 4L * 3600_000L, "Q2"),
            ticket("draw_am_01", "booth_1", "07", 50.0, com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE, serverNow - 4L * 3600_000L, "Q3", voided = true),
            // Booth B1 - today ACTIVE afternoon draw (MUST BE EXCLUDED!)
            ticket("draw_pm_02", "booth_1", "22", 100.0, com.example.data.local.ShiftAccountingState.ACTIVE_TRANSIT, serverNow - 10L * 60_000L, "Q4"),
            // Booth B1 - 2 days ago afternoon draw (past day -> finished, COLLECTED by admin)
            ticket("draw_pm_02", "booth_1", "44", 40.0, com.example.data.local.ShiftAccountingState.SETTLED, twoDaysAgo, "Q5"),
            // Booth B2 - another booth (MUST BE EXCLUDED!)
            ticket("draw_am_01", "booth_2", "07", 500.0, com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE, serverNow - 4L * 3600_000L, "Q6")
        )

        val records = com.example.ui.screens.SellerFinishedDrawsEngine.buildFinishedBoothDraws(
            boothId = "booth_1",
            tenantId = "t1",
            tickets = tickets,
            draws = draws,
            serverNowMillis = serverNow,
            timeZone = tz
        )

        // Only 2 finished shifts for booth_1 (today active draw_pm_02 and booth_2 excluded)
        assertEquals(2, records.size)

        val todayMorning = records.first { it.drawId == "draw_am_01" }
        assertEquals("DRAW_AM_01", todayMorning.shortDrawId)
        assertEquals(50.0, todayMorning.totalSales, 0.001) // 20 + 30 (voided 50 excluded)
        assertEquals("07", todayMorning.winningNumber)
        assertEquals(1600.0, todayMorning.shiftPrize, 0.001) // 20 * 80x
        assertEquals(com.example.ui.screens.AdminCollectionStatus.PENDING, todayMorning.collectionStatus)

        val pastAfternoon = records.first { it.drawId == "draw_pm_02" }
        assertEquals(40.0, pastAfternoon.totalSales, 0.001)
        assertEquals(null, pastAfternoon.winningNumber)
        assertEquals(0.0, pastAfternoon.shiftPrize, 0.001)
        assertEquals(com.example.ui.screens.AdminCollectionStatus.COLLECTED, pastAfternoon.collectionStatus)

        // Filter by today-only date interval -> only todayMorning matches
        val todayOnly = com.example.ui.screens.SellerFinishedDrawsEngine.filterRecords(
            records = records,
            startDateMillis = serverNow,
            endDateMillis = serverNow,
            drawIdFilter = "",
            query = "",
            timeZone = tz
        )
        assertEquals(1, todayOnly.size)
        assertEquals("draw_am_01", todayOnly.single().drawId)

        // Filter by draw type -> only pastAfternoon matches
        val byType = com.example.ui.screens.SellerFinishedDrawsEngine.filterRecords(
            records = records,
            startDateMillis = null,
            endDateMillis = null,
            drawIdFilter = "draw_pm_02",
            query = "",
            timeZone = tz
        )
        assertEquals(1, byType.size)
        assertEquals("draw_pm_02", byType.single().drawId)
    }

    @Test
    fun finishedDrawSnapshotBuilderCapturesSellerAndRotatorSalesOnlyWhenFinished() {
        val tz = java.util.TimeZone.getDefault()
        // Server time: 2026-11-26 14:00:00
        val nowCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val serverNow = nowCal.timeInMillis

        val admin = com.example.data.local.UserEntity(
            id = "admin_1",
            tenantId = "t1",
            username = "admin1",
            fullName = "Carlos Mendoza",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            assignedRaffleName = "La Diaria Oro"
        )
        val seller = com.example.data.local.UserEntity(
            id = "seller_1",
            tenantId = "t1",
            username = "vend1",
            fullName = "María López",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "admin_1",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456"
        )
        val rotator = com.example.data.local.UserEntity(
            id = "rotator_1",
            tenantId = "t1",
            username = "rot1",
            fullName = "José Pérez",
            role = com.example.data.local.UserRole.ROTATOR.name,
            administratorId = "admin_1",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456"
        )
        val booth = com.example.data.local.BoothEntity(
            id = "booth_1",
            tenantId = "t1",
            adminId = "admin_1",
            raffleName = "La Diaria Oro",
            name = "Puesto Central #1",
            location = "Centro",
            assignedSellerId = "seller_1",
            salesLimit = 10_000.0,
            baselineSalesLimit = 10_000.0,
            permittedDrawIdsCsv = "draw_am,draw_empty,draw_pm"
        )

        val finishedByCutoffDraw = com.example.data.local.DrawEntity(
            id = "draw_am",
            tenantId = "t1",
            name = "Mañana 11AM",
            cutoffTime = "11:00", // expired at 14:00
            payoutMultiplier = 80.0,
            winningNumber = null,
            isClosed = false,
            colorHex = 0xFF0F6B7A
        )
        val finishedNoSalesDraw = com.example.data.local.DrawEntity(
            id = "draw_empty",
            tenantId = "t1",
            name = "Extra 12PM",
            cutoffTime = "12:00",
            payoutMultiplier = 70.0,
            winningNumber = "12",
            isClosed = true,
            colorHex = 0xFF7B2D8E
        )
        val stillActiveDraw = com.example.data.local.DrawEntity(
            id = "draw_pm",
            tenantId = "t1",
            name = "Tarde 6PM",
            cutoffTime = "18:00", // still open at 14:00
            payoutMultiplier = 75.0,
            winningNumber = null,
            isClosed = false,
            colorHex = 0xFFC9962B
        )

        fun sale(
            drawId: String,
            sellerId: String,
            number: String,
            amount: Double,
            state: com.example.data.local.ShiftAccountingState,
            qr: String,
            voided: Boolean = false
        ) = TicketSaleEntity(
            tenantId = "t1",
            drawId = drawId,
            boothId = "booth_1",
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = qr,
            physicalPrinted = false,
            shiftState = state.name,
            isVoided = voided,
            createdAt = serverNow - 3L * 3600_000L
        )

        val initialTickets = listOf(
            // Seller sold in finished draw_am
            sale("draw_am", "seller_1", "07", 25.0, com.example.data.local.ShiftAccountingState.ACTIVE_TRANSIT, "Q1"),
            sale("draw_am", "seller_1", "19", 15.0, com.example.data.local.ShiftAccountingState.ACTIVE_TRANSIT, "Q2"),
            // Rotator sold in finished draw_am at same booth
            sale("draw_am", "rotator_1", "07", 10.0, com.example.data.local.ShiftAccountingState.ACTIVE_TRANSIT, "Q3"),
            // Only voided ticket in draw_empty -> net sales 0 -> MUST NOT BE SAVED
            sale("draw_empty", "seller_1", "12", 50.0, com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE, "Q4", voided = true),
            // Active draw_pm -> MUST NOT BE SAVED yet
            sale("draw_pm", "seller_1", "33", 100.0, com.example.data.local.ShiftAccountingState.ACTIVE_TRANSIT, "Q5")
        )

        val phase1 = com.example.data.repository.FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = "t1",
            draws = listOf(finishedByCutoffDraw, finishedNoSalesDraw, stillActiveDraw),
            booths = listOf(booth),
            users = listOf(admin, seller, rotator),
            tickets = initialTickets,
            existingSnapshots = emptyList(),
            serverNowMillis = serverNow,
            timeZone = tz
        )

        // Exactly 2 snapshots: 1 for seller_1 and 1 for rotator_1 in draw_am
        assertEquals(2, phase1.size)
        val sellerSnap = phase1.first { it.sellerId == "seller_1" }
        assertEquals("draw_am", sellerSnap.drawId)
        assertEquals("La Diaria Oro", sellerSnap.raffleName)
        assertEquals("Puesto Central #1", sellerSnap.boothName)
        assertEquals("Carlos Mendoza", sellerSnap.adminName)
        assertEquals("María López", sellerSnap.sellerName)
        assertEquals(com.example.data.local.UserRole.SELLER.name, sellerSnap.sellerRole)
        assertEquals(40.0, sellerSnap.totalSold, 0.001)
        assertEquals(null, sellerSnap.winningNumber)
        assertEquals(0.0, sellerSnap.equivalentPrize, 0.001)
        assertEquals(com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_PENDING, sellerSnap.collectionStatus)

        val rotatorSnap = phase1.first { it.sellerId == "rotator_1" }
        assertEquals("José Pérez", rotatorSnap.sellerName)
        assertEquals(com.example.data.local.UserRole.ROTATOR.name, rotatorSnap.sellerRole)
        assertEquals(10.0, rotatorSnap.totalSold, 0.001)

        // Phase 2: Winning number "07" is declared & admin settles receivables -> updates winning number, prize & COLLECTED
        val declaredDraw = finishedByCutoffDraw.copy(winningNumber = "07", isClosed = true)
        val settledTickets = initialTickets.map {
            if (it.drawId == "draw_am") it.copy(shiftState = com.example.data.local.ShiftAccountingState.SETTLED.name)
            else it
        }
        val phase2 = com.example.data.repository.FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = "t1",
            draws = listOf(declaredDraw, finishedNoSalesDraw, stillActiveDraw),
            booths = listOf(booth),
            users = listOf(admin, seller, rotator),
            tickets = settledTickets,
            existingSnapshots = phase1,
            serverNowMillis = serverNow + 60_000L,
            timeZone = tz
        )

        val updatedSeller = phase2.first { it.sellerId == "seller_1" }
        assertEquals("07", updatedSeller.winningNumber)
        assertEquals(2000.0, updatedSeller.equivalentPrize, 0.001) // 25 * 80x
        assertEquals(com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_COLLECTED, updatedSeller.collectionStatus)

        val updatedRotator = phase2.first { it.sellerId == "rotator_1" }
        assertEquals("07", updatedRotator.winningNumber)
        assertEquals(800.0, updatedRotator.equivalentPrize, 0.001) // 10 * 80x
        assertEquals(com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_COLLECTED, updatedRotator.collectionStatus)

        // Re-running with no changes yields 0 snapshots to upsert (idempotent)
        val toUpsert = com.example.data.repository.FinishedDrawSnapshotBuilder.findSnapshotsToUpsert(phase2, phase2)
        assertEquals(0, toUpsert.size)
    }

    @Test
    fun executiveWinningNumberDeclarationUpdatesAllInternalSellersSameDrawSameDateOnly() {
        val tz = java.util.TimeZone.getDefault()
        // Target date: 2026-11-26 14:00:00
        val todayCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayNow = todayCal.timeInMillis
        val todayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(todayNow, tz)
        val yesterdayMillis = todayNow - 86_400_000L
        val yesterdayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(yesterdayMillis, tz)

        val internalTenant = com.example.security.SecurityConstants.TENANT_INTERNAL
        val externalTenant = "tenant_ext_demo"

        val adminInternal = com.example.data.local.UserEntity(
            id = "adm_int",
            tenantId = internalTenant,
            username = "admint",
            fullName = "Admin Interno",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false,
            assignedRaffleName = "La Diaria"
        )
        val sellerInt1 = com.example.data.local.UserEntity(
            id = "vend_int_1",
            tenantId = internalTenant,
            username = "v1",
            fullName = "Vendedor Uno",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "adm_int",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        val rotatorInt2 = com.example.data.local.UserEntity(
            id = "rot_int_2",
            tenantId = internalTenant,
            username = "r2",
            fullName = "Rotador Dos",
            role = com.example.data.local.UserRole.ROTATOR.name,
            administratorId = "adm_int",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        val sellerExternal = com.example.data.local.UserEntity(
            id = "vend_ext_1",
            tenantId = externalTenant,
            username = "vext",
            fullName = "Vendedor Externo",
            role = com.example.data.local.UserRole.SELLER.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true
        )

        val boothInt1 = com.example.data.local.BoothEntity(
            id = "b_int_1",
            tenantId = internalTenant,
            adminId = "adm_int",
            raffleName = "La Diaria",
            name = "Puesto Norte",
            location = "Norte",
            assignedSellerId = "vend_int_1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_11am,draw_3pm",
            isExternalRental = false
        )
        val boothInt2 = com.example.data.local.BoothEntity(
            id = "b_int_2",
            tenantId = internalTenant,
            adminId = "adm_int",
            raffleName = "La Diaria",
            name = "Puesto Sur",
            location = "Sur",
            assignedSellerId = "rot_int_2",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_11am,draw_3pm",
            isExternalRental = false
        )
        val boothExt = com.example.data.local.BoothEntity(
            id = "b_ext_1",
            tenantId = externalTenant,
            adminId = "adm_ext",
            raffleName = "Rifa Externa",
            name = "Puesto Ext",
            location = "Ext",
            assignedSellerId = "vend_ext_1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_ext_11am",
            isExternalRental = true
        )

        val draw11am = com.example.data.local.DrawEntity(
            id = "draw_11am",
            tenantId = internalTenant,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 75.0,
            winningNumber = "24",
            isClosed = true,
            colorHex = 0xFF0F6B7A
        )
        val draw3pm = com.example.data.local.DrawEntity(
            id = "draw_3pm",
            tenantId = internalTenant,
            name = "Tarde 3PM",
            cutoffTime = "15:00",
            payoutMultiplier = 80.0,
            winningNumber = null,
            isClosed = false,
            colorHex = 0xFFC9962B
        )
        val drawExtSameName = com.example.data.local.DrawEntity(
            id = "draw_ext_11am",
            tenantId = externalTenant,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 75.0,
            winningNumber = null,
            isClosed = true,
            colorHex = 0xFF0F6B7A
        )

        fun sale(
            tenantId: String,
            drawId: String,
            boothId: String,
            sellerId: String,
            number: String,
            amount: Double,
            createdAt: Long,
            qr: String,
            voided: Boolean = false
        ) = TicketSaleEntity(
            tenantId = tenantId,
            drawId = drawId,
            boothId = boothId,
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = qr,
            physicalPrinted = false,
            shiftState = com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE.name,
            isVoided = voided,
            createdAt = createdAt
        )

        val tickets = listOf(
            // Internal Seller 1 sold #24 twice (C$20 + C$10 = C$30) + #05 (C$50) + voided #24 (C$100) on TODAY
            sale(internalTenant, "draw_11am", "b_int_1", "vend_int_1", "24", 20.0, todayNow - 3 * 3600_000L, "Q1"),
            sale(internalTenant, "draw_11am", "b_int_1", "vend_int_1", "24", 10.0, todayNow - 3 * 3600_000L, "Q2"),
            sale(internalTenant, "draw_11am", "b_int_1", "vend_int_1", "05", 50.0, todayNow - 3 * 3600_000L, "Q3"),
            sale(internalTenant, "draw_11am", "b_int_1", "vend_int_1", "24", 100.0, todayNow - 3 * 3600_000L, "Q4", voided = true),
            // Internal Rotator 2 sold #99 only (0 on winning #24 -> Premio = 0.0) on TODAY (not yet saved in existingSnapshots!)
            sale(internalTenant, "draw_11am", "b_int_2", "rot_int_2", "99", 40.0, todayNow - 3 * 3600_000L, "Q5"),
            // Internal Seller 1 yesterday same draw (different date -> MUST NOT BE MODIFIED!)
            sale(internalTenant, "draw_11am", "b_int_1", "vend_int_1", "24", 60.0, yesterdayMillis, "Q6"),
            // Internal Seller 1 today different draw 3pm (MUST NOT BE MODIFIED!)
            sale(internalTenant, "draw_3pm", "b_int_1", "vend_int_1", "24", 25.0, todayNow - 3600_000L, "Q7"),
            // External seller same draw name & same date (MUST NOT BE MODIFIED!)
            sale(externalTenant, "draw_ext_11am", "b_ext_1", "vend_ext_1", "24", 50.0, todayNow - 3 * 3600_000L, "Q8")
        )

        val existingSnapshots = listOf(
            // Already persisted snapshot for internal seller 1 today (without winner yet)
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_11am_b_int_1_vend_int_1_$todayKey",
                tenantId = internalTenant,
                drawId = "draw_11am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 75.0,
                raffleName = "La Diaria",
                boothId = "b_int_1",
                boothName = "Puesto Norte",
                adminId = "adm_int",
                adminName = "Admin Interno",
                sellerId = "vend_int_1",
                sellerName = "Vendedor Uno",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = todayKey,
                shiftDateMillis = todayNow - 3 * 3600_000L,
                totalSold = 80.0,
                playCount = 3,
                winningNumber = null,
                equivalentPrize = 0.0
            ),
            // Yesterday's snapshot for same draw (MUST stay untouched with previous winner "09")
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_11am_b_int_1_vend_int_1_$yesterdayKey",
                tenantId = internalTenant,
                drawId = "draw_11am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 75.0,
                raffleName = "La Diaria",
                boothId = "b_int_1",
                boothName = "Puesto Norte",
                adminId = "adm_int",
                adminName = "Admin Interno",
                sellerId = "vend_int_1",
                sellerName = "Vendedor Uno",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = yesterdayKey,
                shiftDateMillis = yesterdayMillis,
                totalSold = 60.0,
                playCount = 1,
                winningNumber = "09",
                equivalentPrize = 0.0
            ),
            // External seller snapshot for today (MUST NOT be touched!)
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_ext_11am_b_ext_1_vend_ext_1_$todayKey",
                tenantId = externalTenant,
                drawId = "draw_ext_11am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 75.0,
                raffleName = "Rifa Externa",
                boothId = "b_ext_1",
                boothName = "Puesto Ext",
                adminId = "adm_ext",
                adminName = "Admin Ext",
                sellerId = "vend_ext_1",
                sellerName = "Vendedor Externo",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = todayKey,
                shiftDateMillis = todayNow - 3 * 3600_000L,
                totalSold = 50.0,
                playCount = 1,
                winningNumber = null,
                equivalentPrize = 0.0
            )
        )

        val updated = com.example.data.repository.FinishedDrawSnapshotBuilder.applyDeclaredWinningNumberToRecords(
            declaredDraw = draw11am,
            winningNumber = "24",
            targetDayKey = todayKey,
            allDraws = listOf(draw11am, draw3pm, drawExtSameName),
            allBooths = listOf(boothInt1, boothInt2, boothExt),
            allUsers = listOf(adminInternal, sellerInt1, rotatorInt2, sellerExternal),
            allTickets = tickets,
            existingSnapshots = existingSnapshots,
            internalSellersOnly = true,
            serverNowMillis = todayNow,
            timeZone = tz
        )

        // Exactly 2 internal seller/rotator records for draw_11am on TODAY (yesterday, draw_3pm, and external excluded)
        assertEquals(2, updated.size)
        assertTrue(updated.all { it.shiftDayKey == todayKey })
        assertTrue(updated.none { it.sellerId == "vend_ext_1" })
        assertTrue(updated.none { it.drawId == "draw_3pm" })

        val updatedSeller1 = updated.first { it.sellerId == "vend_int_1" }
        assertEquals("24", updatedSeller1.winningNumber)
        // Winning matrix sale on #24 = (20 + 10) = 30.0 (voided 100 excluded); Premio = 30.0 * 75.0 = 2250.0
        assertEquals(2250.0, updatedSeller1.equivalentPrize, 0.001)
        assertEquals(2, updatedSeller1.winningPlayCount)
        assertEquals(80.0, updatedSeller1.totalSold, 0.001)

        val updatedRotator2 = updated.first { it.sellerId == "rot_int_2" }
        assertEquals("24", updatedRotator2.winningNumber)
        assertEquals(0.0, updatedRotator2.equivalentPrize, 0.001) // Sold #99, not #24
        assertEquals(0, updatedRotator2.winningPlayCount)
        assertEquals(40.0, updatedRotator2.totalSold, 0.001)
    }

    @Test
    fun externalAdminWinningNumberDeclarationUpdatesOnlyOwnExternalSellersSameDrawSameDate() {
        val tz = java.util.TimeZone.getDefault()
        val todayCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayNow = todayCal.timeInMillis
        val todayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(todayNow, tz)
        val yesterdayMillis = todayNow - 86_400_000L
        val yesterdayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(yesterdayMillis, tz)

        val extTenantA = "tenant_ext_alpha"
        val internalTenant = com.example.security.SecurityConstants.TENANT_INTERNAL

        val extAdminA = com.example.data.local.UserEntity(
            id = "ext_adm_A",
            tenantId = extTenantA,
            username = "ext_a",
            fullName = "Admin Externo A",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true,
            assignedRaffleName = "Rifa Alfa"
        )
        val extSellerA1 = com.example.data.local.UserEntity(
            id = "ext_vend_A1",
            tenantId = extTenantA,
            username = "va1",
            fullName = "Vendedor Ext A1",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "ext_adm_A",
            createdByUserId = "ext_adm_A",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true
        )
        val extRotatorA2 = com.example.data.local.UserEntity(
            id = "ext_rot_A2",
            tenantId = extTenantA,
            username = "ra2",
            fullName = "Rotador Ext A2",
            role = com.example.data.local.UserRole.ROTATOR.name,
            administratorId = "ext_adm_A",
            createdByUserId = "ext_adm_A",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true
        )
        // Another external seller belonging to a DIFFERENT external admin B (even if in same tenant)
        val extSellerOtherAdminB = com.example.data.local.UserEntity(
            id = "ext_vend_B1",
            tenantId = extTenantA,
            username = "vb1",
            fullName = "Vendedor Ext B1",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "ext_adm_B",
            createdByUserId = "ext_adm_B",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true
        )
        // Internal seller (must never be touched!)
        val internalSeller = com.example.data.local.UserEntity(
            id = "int_vend_1",
            tenantId = internalTenant,
            username = "vi1",
            fullName = "Vendedor Interno",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "int_adm",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )

        val boothA1 = com.example.data.local.BoothEntity(
            id = "b_ext_A1",
            tenantId = extTenantA,
            adminId = "ext_adm_A",
            raffleName = "Rifa Alfa",
            name = "Puesto Alfa 1",
            location = "Norte",
            assignedSellerId = "ext_vend_A1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_ext_11am,draw_ext_3pm",
            isExternalRental = true
        )
        val boothA2 = com.example.data.local.BoothEntity(
            id = "b_ext_A2",
            tenantId = extTenantA,
            adminId = "ext_adm_A",
            raffleName = "Rifa Alfa",
            name = "Puesto Alfa 2",
            location = "Sur",
            assignedSellerId = "ext_rot_A2",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_ext_11am",
            isExternalRental = true
        )
        val boothB1 = com.example.data.local.BoothEntity(
            id = "b_ext_B1",
            tenantId = extTenantA,
            adminId = "ext_adm_B",
            raffleName = "Rifa Beta",
            name = "Puesto Beta 1",
            location = "Este",
            assignedSellerId = "ext_vend_B1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_ext_11am",
            isExternalRental = true
        )
        val boothInt = com.example.data.local.BoothEntity(
            id = "b_int_1",
            tenantId = internalTenant,
            adminId = "int_adm",
            raffleName = "Rifa Interna",
            name = "Puesto Interno",
            location = "Centro",
            assignedSellerId = "int_vend_1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_int_11am",
            isExternalRental = false
        )

        val drawExt11am = com.example.data.local.DrawEntity(
            id = "draw_ext_11am",
            tenantId = extTenantA,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 85.0,
            winningNumber = "37",
            isClosed = true,
            colorHex = 0xFF7B2D8E
        )
        val drawExt3pm = com.example.data.local.DrawEntity(
            id = "draw_ext_3pm",
            tenantId = extTenantA,
            name = "Tarde 3PM",
            cutoffTime = "15:00",
            payoutMultiplier = 80.0,
            winningNumber = null,
            isClosed = false,
            colorHex = 0xFFC9962B
        )
        val drawInt11am = com.example.data.local.DrawEntity(
            id = "draw_int_11am",
            tenantId = internalTenant,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            winningNumber = null,
            isClosed = true,
            colorHex = 0xFF0F6B7A
        )

        fun sale(
            tenantId: String,
            drawId: String,
            boothId: String,
            sellerId: String,
            number: String,
            amount: Double,
            createdAt: Long,
            qr: String,
            voided: Boolean = false
        ) = TicketSaleEntity(
            tenantId = tenantId,
            drawId = drawId,
            boothId = boothId,
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = qr,
            physicalPrinted = false,
            shiftState = com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE.name,
            isVoided = voided,
            createdAt = createdAt
        )

        val tickets = listOf(
            // External Seller A1 (Admin A): #37 -> C$15 + C$25 = C$40 (voided C$50 excluded), #10 -> C$20
            sale(extTenantA, "draw_ext_11am", "b_ext_A1", "ext_vend_A1", "37", 15.0, todayNow - 3 * 3600_000L, "EA1"),
            sale(extTenantA, "draw_ext_11am", "b_ext_A1", "ext_vend_A1", "37", 25.0, todayNow - 3 * 3600_000L, "EA2"),
            sale(extTenantA, "draw_ext_11am", "b_ext_A1", "ext_vend_A1", "10", 20.0, todayNow - 3 * 3600_000L, "EA3"),
            sale(extTenantA, "draw_ext_11am", "b_ext_A1", "ext_vend_A1", "37", 50.0, todayNow - 3 * 3600_000L, "EA4", voided = true),
            // External Rotator A2 (Admin A, not yet saved): #37 -> C$10
            sale(extTenantA, "draw_ext_11am", "b_ext_A2", "ext_rot_A2", "37", 10.0, todayNow - 3 * 3600_000L, "EA5"),
            // External Seller A1 yesterday same draw (MUST NOT BE MODIFIED!)
            sale(extTenantA, "draw_ext_11am", "b_ext_A1", "ext_vend_A1", "37", 30.0, yesterdayMillis, "EA6"),
            // External Seller A1 today different draw 3PM (MUST NOT BE MODIFIED!)
            sale(extTenantA, "draw_ext_3pm", "b_ext_A1", "ext_vend_A1", "37", 10.0, todayNow - 3600_000L, "EA7"),
            // External Seller B1 (belongs to Admin B -> MUST NOT BE MODIFIED!)
            sale(extTenantA, "draw_ext_11am", "b_ext_B1", "ext_vend_B1", "37", 50.0, todayNow - 3 * 3600_000L, "EB1"),
            // Internal Seller (MUST NOT BE MODIFIED!)
            sale(internalTenant, "draw_int_11am", "b_int_1", "int_vend_1", "37", 50.0, todayNow - 3 * 3600_000L, "INT1")
        )

        val existingSnapshots = listOf(
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_ext_11am_b_ext_A1_ext_vend_A1_$todayKey",
                tenantId = extTenantA,
                drawId = "draw_ext_11am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF7B2D8E,
                cutoffTime = "11:00",
                payoutMultiplier = 85.0,
                raffleName = "Rifa Alfa",
                boothId = "b_ext_A1",
                boothName = "Puesto Alfa 1",
                adminId = "ext_adm_A",
                adminName = "Admin Externo A",
                sellerId = "ext_vend_A1",
                sellerName = "Vendedor Ext A1",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = todayKey,
                shiftDateMillis = todayNow - 3 * 3600_000L,
                totalSold = 60.0,
                playCount = 3,
                winningNumber = null,
                equivalentPrize = 0.0
            ),
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_ext_11am_b_ext_A1_ext_vend_A1_$yesterdayKey",
                tenantId = extTenantA,
                drawId = "draw_ext_11am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF7B2D8E,
                cutoffTime = "11:00",
                payoutMultiplier = 85.0,
                raffleName = "Rifa Alfa",
                boothId = "b_ext_A1",
                boothName = "Puesto Alfa 1",
                adminId = "ext_adm_A",
                adminName = "Admin Externo A",
                sellerId = "ext_vend_A1",
                sellerName = "Vendedor Ext A1",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = yesterdayKey,
                shiftDateMillis = yesterdayMillis,
                totalSold = 30.0,
                playCount = 1,
                winningNumber = "02",
                equivalentPrize = 0.0
            ),
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_ext_11am_b_ext_B1_ext_vend_B1_$todayKey",
                tenantId = extTenantA,
                drawId = "draw_ext_11am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF7B2D8E,
                cutoffTime = "11:00",
                payoutMultiplier = 85.0,
                raffleName = "Rifa Beta",
                boothId = "b_ext_B1",
                boothName = "Puesto Beta 1",
                adminId = "ext_adm_B",
                adminName = "Admin Externo B",
                sellerId = "ext_vend_B1",
                sellerName = "Vendedor Ext B1",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = todayKey,
                shiftDateMillis = todayNow - 3 * 3600_000L,
                totalSold = 50.0,
                playCount = 1,
                winningNumber = null,
                equivalentPrize = 0.0
            )
        )

        val updated = com.example.data.repository.FinishedDrawSnapshotBuilder.applyDeclaredWinningNumberToRecords(
            declaredDraw = drawExt11am,
            winningNumber = "37",
            targetDayKey = todayKey,
            allDraws = listOf(drawExt11am, drawExt3pm, drawInt11am),
            allBooths = listOf(boothA1, boothA2, boothB1, boothInt),
            allUsers = listOf(extAdminA, extSellerA1, extRotatorA2, extSellerOtherAdminB, internalSeller),
            allTickets = tickets,
            existingSnapshots = existingSnapshots,
            internalSellersOnly = false,
            serverNowMillis = todayNow,
            scopedExternalAdminId = "ext_adm_A",
            timeZone = tz
        )

        // Strictly ONLY ext_vend_A1 and ext_rot_A2 for draw_ext_11am on TODAY!
        assertEquals(2, updated.size)
        assertTrue(updated.all { it.shiftDayKey == todayKey })
        assertTrue(updated.all { it.adminId == "ext_adm_A" })
        assertTrue(updated.none { it.sellerId == "ext_vend_B1" })
        assertTrue(updated.none { it.sellerId == "int_vend_1" })
        assertTrue(updated.none { it.drawId == "draw_ext_3pm" })

        val updatedA1 = updated.first { it.sellerId == "ext_vend_A1" }
        assertEquals("37", updatedA1.winningNumber)
        // Winning matrix sale on #37 = (15 + 25) = 40.0 * 85x = 3400.0
        assertEquals(3400.0, updatedA1.equivalentPrize, 0.001)
        assertEquals(2, updatedA1.winningPlayCount)
        assertEquals(60.0, updatedA1.totalSold, 0.001)

        val updatedA2 = updated.first { it.sellerId == "ext_rot_A2" }
        assertEquals("37", updatedA2.winningNumber)
        // Winning matrix sale on #37 = 10.0 * 85x = 850.0
        assertEquals(850.0, updatedA2.equivalentPrize, 0.001)
        assertEquals(1, updatedA2.winningPlayCount)
    }

    @Test
    fun dailyDrawRegistryBuilderCreatesDailyEntriesWithUniqueIdentifiersPerDate() {
        val tz = java.util.TimeZone.getDefault()
        val day1Cal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val day1Morning = day1Cal.timeInMillis
        val day1Key = com.example.data.repository.DailyDrawRegistryBuilder.dayKeyOf(day1Morning, tz)
        val day2Morning = day1Morning + 86_400_000L
        val day2Key = com.example.data.repository.DailyDrawRegistryBuilder.dayKeyOf(day2Morning, tz)

        val tenantId = com.example.security.SecurityConstants.TENANT_INTERNAL
        val owner = com.example.data.local.UserEntity(
            id = "owner_1",
            tenantId = tenantId,
            username = "dueno",
            fullName = "Dueño Principal",
            role = com.example.data.local.UserRole.OWNER.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456"
        )
        val drawAm = com.example.data.local.DrawEntity(
            id = "draw_am",
            tenantId = tenantId,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 15000.0,
            colorHex = 0xFF0F6B7A
        )
        val drawPm = com.example.data.local.DrawEntity(
            id = "draw_pm",
            tenantId = tenantId,
            name = "Noche 9PM",
            cutoffTime = "21:00",
            payoutMultiplier = 75.0,
            maxTotalRiskCap = 12000.0,
            colorHex = 0xFFC9962B
        )
        val draws = listOf(drawAm, drawPm)

        // Day 1: automatically creates 2 daily records with today's date and distinct unique identifiers
        val day1Entries = com.example.data.repository.DailyDrawRegistryBuilder.buildEntriesToUpsert(
            tenantId = tenantId,
            draws = draws,
            existingEntries = emptyList(),
            serverNowMillis = day1Morning,
            actor = owner,
            timeZone = tz
        )
        assertEquals(2, day1Entries.size)
        assertTrue(day1Entries.all { it.drawDateKey == day1Key })
        assertTrue(day1Entries.all { it.dailyIdentifier.startsWith("SRT-${day1Key.replace("-", "")}-") })
        assertEquals(2, day1Entries.map { it.dailyIdentifier }.toSet().size)
        assertTrue(day1Entries.all { it.status == com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE })

        // Idempotent re-sync at same time produces 0 redundant writes
        val noOpSync = com.example.data.repository.DailyDrawRegistryBuilder.buildEntriesToUpsert(
            tenantId = tenantId,
            draws = draws,
            existingEntries = day1Entries,
            serverNowMillis = day1Morning + 60_000L,
            actor = owner,
            timeZone = tz
        )
        assertEquals(0, noOpSync.size)

        // Owner declares winning number "45" for drawAm on Day 1
        val existingDay1Am = day1Entries.first { it.drawId == "draw_am" }
        val declaredDay1Am = com.example.data.repository.DailyDrawRegistryBuilder.buildDeclaredWinnerEntry(
            draw = drawAm.copy(winningNumber = "45", isClosed = true),
            winningNumber = "45",
            actor = owner,
            existingEntry = existingDay1Am,
            serverNowMillis = day1Morning + 3 * 3600_000L,
            timeZone = tz
        )
        assertEquals(existingDay1Am.dailyIdentifier, declaredDay1Am.dailyIdentifier)
        assertEquals("45", declaredDay1Am.winningNumber)
        assertEquals(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_DECLARED, declaredDay1Am.status)
        assertEquals("Dueño Principal", declaredDay1Am.declaredByName)

        // Day 2 rollover: creates 2 brand new records for Day 2 with new identifiers & closes Day 1's still-active drawPm
        val day1FinalState = listOf(declaredDay1Am, day1Entries.first { it.drawId == "draw_pm" })
        val day2Updates = com.example.data.repository.DailyDrawRegistryBuilder.buildEntriesToUpsert(
            tenantId = tenantId,
            draws = listOf(drawAm.copy(winningNumber = "45", isClosed = true), drawPm),
            existingEntries = day1FinalState,
            serverNowMillis = day2Morning,
            actor = owner,
            timeZone = tz
        )
        // 1 closed prior-day entry (draw_pm from day 1) + 2 brand new Day 2 entries
        assertEquals(3, day2Updates.size)
        val closedDay1Pm = day2Updates.first { it.drawId == "draw_pm" && it.drawDateKey == day1Key }
        assertEquals(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_CLOSED, closedDay1Pm.status)

        val day2Created = day2Updates.filter { it.drawDateKey == day2Key }
        assertEquals(2, day2Created.size)
        assertTrue(day2Created.all { it.dailyIdentifier.startsWith("SRT-${day2Key.replace("-", "")}-") })
        // Yesterday's winner "45" must NOT leak onto Day 2's fresh draw_am entry
        val day2Am = day2Created.first { it.drawId == "draw_am" }
        assertEquals(null, day2Am.winningNumber)
    }

    @Test
    fun ownerModifyingWinningNumberForSpecificDateAndDrawUpdatesAllMatchingInternalSellersAndRecalculatesPrize() {
        val tz = java.util.TimeZone.getDefault()
        // Specific past date: 2026-11-24 12:00:00
        val pastDateCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 24, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val pastDateMillis = pastDateCal.timeInMillis
        val pastDayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(pastDateMillis, tz)

        // Different date: 2026-11-25 12:00:00
        val otherDateMillis = pastDateMillis + 86_400_000L
        val otherDayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(otherDateMillis, tz)

        // Current server time: 2026-11-26 14:00:00
        val nowMillis = pastDateMillis + 2L * 86_400_000L + 2L * 3600_000L

        val internalTenant = com.example.security.SecurityConstants.TENANT_INTERNAL
        val externalTenant = "tenant_ext_other"

        val owner = com.example.data.local.UserEntity(
            id = "owner_1",
            tenantId = internalTenant,
            username = "dueno",
            fullName = "Dueño Principal",
            role = com.example.data.local.UserRole.OWNER.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456"
        )
        val adminInt = com.example.data.local.UserEntity(
            id = "adm_int",
            tenantId = internalTenant,
            username = "admint",
            fullName = "Admin Interno",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false,
            assignedRaffleName = "La Diaria"
        )
        val sellerInt1 = com.example.data.local.UserEntity(
            id = "vend_int_1",
            tenantId = internalTenant,
            username = "v1",
            fullName = "Vendedor Interno 1",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "adm_int",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        val rotatorInt2 = com.example.data.local.UserEntity(
            id = "rot_int_2",
            tenantId = internalTenant,
            username = "r2",
            fullName = "Rotador Interno 2",
            role = com.example.data.local.UserRole.ROTATOR.name,
            administratorId = "adm_int",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        val sellerExt = com.example.data.local.UserEntity(
            id = "vend_ext_1",
            tenantId = externalTenant,
            username = "vext",
            fullName = "Vendedor Externo",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "adm_ext",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true
        )

        val boothInt1 = com.example.data.local.BoothEntity(
            id = "b_int_1",
            tenantId = internalTenant,
            adminId = "adm_int",
            raffleName = "La Diaria",
            name = "Puesto 1",
            location = "Centro",
            assignedSellerId = "vend_int_1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_am",
            isExternalRental = false
        )
        val boothInt2 = com.example.data.local.BoothEntity(
            id = "b_int_2",
            tenantId = internalTenant,
            adminId = "adm_int",
            raffleName = "La Diaria",
            name = "Puesto 2",
            location = "Este",
            assignedSellerId = "rot_int_2",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_am",
            isExternalRental = false
        )
        val boothExt = com.example.data.local.BoothEntity(
            id = "b_ext_1",
            tenantId = externalTenant,
            adminId = "adm_ext",
            raffleName = "Rifa Externa",
            name = "Puesto Ext",
            location = "Oeste",
            assignedSellerId = "vend_ext_1",
            salesLimit = 5000.0,
            baselineSalesLimit = 5000.0,
            permittedDrawIdsCsv = "draw_ext_am",
            isExternalRental = true
        )

        val drawAm = com.example.data.local.DrawEntity(
            id = "draw_am",
            tenantId = internalTenant,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            winningNumber = "07",
            isClosed = true,
            colorHex = 0xFF0F6B7A
        )
        val drawExtSameName = com.example.data.local.DrawEntity(
            id = "draw_ext_am",
            tenantId = externalTenant,
            name = "Mañana 11AM",
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            winningNumber = "07",
            isClosed = true,
            colorHex = 0xFF0F6B7A
        )

        fun ticket(
            tenantId: String,
            drawId: String,
            boothId: String,
            sellerId: String,
            number: String,
            amount: Double,
            createdAt: Long,
            qr: String
        ) = TicketSaleEntity(
            tenantId = tenantId,
            drawId = drawId,
            boothId = boothId,
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = qr,
            physicalPrinted = false,
            shiftState = com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE.name,
            isVoided = false,
            createdAt = createdAt
        )

        val tickets = listOf(
            // Past date (2026-11-24): Internal Seller 1 sold #07 (C$20) and #19 (C$15)
            ticket(internalTenant, "draw_am", "b_int_1", "vend_int_1", "07", 20.0, pastDateMillis - 2 * 3600_000L, "Q1"),
            ticket(internalTenant, "draw_am", "b_int_1", "vend_int_1", "19", 15.0, pastDateMillis - 2 * 3600_000L, "Q2"),
            // Past date (2026-11-24): Internal Rotator 2 sold #19 (C$10)
            ticket(internalTenant, "draw_am", "b_int_2", "rot_int_2", "19", 10.0, pastDateMillis - 2 * 3600_000L, "Q3"),
            // Different date (2026-11-25): Internal Seller 1 sold #07 (C$30) -> MUST STAY UNTOUCHED
            ticket(internalTenant, "draw_am", "b_int_1", "vend_int_1", "07", 30.0, otherDateMillis - 2 * 3600_000L, "Q4"),
            // Past date (2026-11-24): External Seller sold #19 (C$50) -> MUST STAY UNTOUCHED
            ticket(externalTenant, "draw_ext_am", "b_ext_1", "vend_ext_1", "19", 50.0, pastDateMillis - 2 * 3600_000L, "Q5")
        )

        // Existing snapshots originally declared with winner "07"
        val existingSnapshots = listOf(
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_am_b_int_1_vend_int_1_$pastDayKey",
                tenantId = internalTenant,
                drawId = "draw_am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 80.0,
                raffleName = "La Diaria",
                boothId = "b_int_1",
                boothName = "Puesto 1",
                adminId = "adm_int",
                adminName = "Admin Interno",
                sellerId = "vend_int_1",
                sellerName = "Vendedor Interno 1",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L,
                totalSold = 35.0,
                playCount = 2,
                winningNumber = "07",
                equivalentPrize = 1600.0,
                winningPlayCount = 1
            ),
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_am_b_int_2_rot_int_2_$pastDayKey",
                tenantId = internalTenant,
                drawId = "draw_am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 80.0,
                raffleName = "La Diaria",
                boothId = "b_int_2",
                boothName = "Puesto 2",
                adminId = "adm_int",
                adminName = "Admin Interno",
                sellerId = "rot_int_2",
                sellerName = "Rotador Interno 2",
                sellerRole = com.example.data.local.UserRole.ROTATOR.name,
                shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L,
                totalSold = 10.0,
                playCount = 1,
                winningNumber = "07",
                equivalentPrize = 0.0,
                winningPlayCount = 0
            ),
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_am_b_int_1_vend_int_1_$otherDayKey",
                tenantId = internalTenant,
                drawId = "draw_am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 80.0,
                raffleName = "La Diaria",
                boothId = "b_int_1",
                boothName = "Puesto 1",
                adminId = "adm_int",
                adminName = "Admin Interno",
                sellerId = "vend_int_1",
                sellerName = "Vendedor Interno 1",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = otherDayKey,
                shiftDateMillis = otherDateMillis - 2 * 3600_000L,
                totalSold = 30.0,
                playCount = 1,
                winningNumber = "07",
                equivalentPrize = 2400.0,
                winningPlayCount = 1
            ),
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_ext_am_b_ext_1_vend_ext_1_$pastDayKey",
                tenantId = externalTenant,
                drawId = "draw_ext_am",
                drawName = "Mañana 11AM",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                payoutMultiplier = 80.0,
                raffleName = "Rifa Externa",
                boothId = "b_ext_1",
                boothName = "Puesto Ext",
                adminId = "adm_ext",
                adminName = "Admin Ext",
                sellerId = "vend_ext_1",
                sellerName = "Vendedor Externo",
                sellerRole = com.example.data.local.UserRole.SELLER.name,
                shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L,
                totalSold = 50.0,
                playCount = 1,
                winningNumber = "07",
                equivalentPrize = 0.0,
                winningPlayCount = 0
            )
        )

        // Step 1: Owner updates daily registry entry for specific past date (2026-11-24) from "07" -> "19"
        val initialRegistryEntry = com.example.data.repository.DailyDrawRegistryBuilder.buildDeclaredWinnerEntry(
            draw = drawAm,
            winningNumber = "07",
            actor = owner,
            existingEntry = null,
            serverNowMillis = pastDateMillis,
            targetDateMillis = pastDateMillis,
            timeZone = tz
        )
        val modifiedRegistryEntry = com.example.data.repository.DailyDrawRegistryBuilder.buildDeclaredWinnerEntry(
            draw = drawAm,
            winningNumber = "19",
            actor = owner,
            existingEntry = initialRegistryEntry,
            serverNowMillis = nowMillis,
            targetDateMillis = pastDateMillis,
            timeZone = tz
        )
        assertEquals(pastDayKey, modifiedRegistryEntry.drawDateKey)
        assertEquals(initialRegistryEntry.dailyIdentifier, modifiedRegistryEntry.dailyIdentifier)
        assertEquals("19", modifiedRegistryEntry.winningNumber)
        assertEquals(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_DECLARED, modifiedRegistryEntry.status)

        // Step 2: Propagate Owner's modification to internal sellers & rotators matching draw name & specific date
        val updatedRecords = com.example.data.repository.FinishedDrawSnapshotBuilder.applyDeclaredWinningNumberToRecords(
            declaredDraw = drawAm,
            winningNumber = "19",
            targetDayKey = modifiedRegistryEntry.drawDateKey,
            allDraws = listOf(drawAm, drawExtSameName),
            allBooths = listOf(boothInt1, boothInt2, boothExt),
            allUsers = listOf(owner, adminInt, sellerInt1, rotatorInt2, sellerExt),
            allTickets = tickets,
            existingSnapshots = existingSnapshots,
            internalSellersOnly = true,
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        // Exactly 2 internal records (Seller 1 + Rotator 2) on 2026-11-24 updated; other date & external untouched
        assertEquals(2, updatedRecords.size)
        assertTrue(updatedRecords.all { it.shiftDayKey == pastDayKey })
        assertTrue(updatedRecords.none { it.shiftDayKey == otherDayKey })
        assertTrue(updatedRecords.none { it.sellerId == "vend_ext_1" })

        val updatedSeller1 = updatedRecords.first { it.sellerId == "vend_int_1" }
        assertEquals("19", updatedSeller1.winningNumber)
        assertEquals(1200.0, updatedSeller1.equivalentPrize, 0.001) // #19 C$15 * 80x = C$1,200 (was C$1,600 for #07)
        assertEquals(1, updatedSeller1.winningPlayCount)

        val updatedRotator2 = updatedRecords.first { it.sellerId == "rot_int_2" }
        assertEquals("19", updatedRotator2.winningNumber)
        assertEquals(800.0, updatedRotator2.equivalentPrize, 0.001) // #19 C$10 * 80x = C$800 (was C$0 for #07)
        assertEquals(1, updatedRotator2.winningPlayCount)
    }

    @Test
    fun ownerModificationUpdatesOnlyPendingInternalDrawsAndNotifiesEachAdministrator() {
        val tz = java.util.TimeZone.getDefault()
        val pastDateCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 24, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val pastDateMillis = pastDateCal.timeInMillis
        val pastDayKey = com.example.data.repository.FinishedDrawSnapshotBuilder.dayKeyOf(pastDateMillis, tz)
        val nowMillis = pastDateMillis + 2L * 86_400_000L

        val internalTenant = com.example.security.SecurityConstants.TENANT_INTERNAL
        val externalTenant = "tenant_ext_saas"

        val owner = com.example.data.local.UserEntity(
            id = "owner_1",
            tenantId = internalTenant,
            username = "dueno",
            fullName = "Dueño Maestro",
            role = com.example.data.local.UserRole.OWNER.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456"
        )
        val adminA = com.example.data.local.UserEntity(
            id = "adm_A",
            tenantId = internalTenant,
            username = "adma",
            fullName = "Admin Norte",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false,
            assignedRaffleName = "La Diaria"
        )
        val adminB = com.example.data.local.UserEntity(
            id = "adm_B",
            tenantId = internalTenant,
            username = "admb",
            fullName = "Admin Sur",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false,
            assignedRaffleName = "La Diaria"
        )
        val adminExt = com.example.data.local.UserEntity(
            id = "adm_ext",
            tenantId = externalTenant,
            username = "admext",
            fullName = "Admin Externo",
            role = com.example.data.local.UserRole.ADMINISTRATOR.name,
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true,
            assignedRaffleName = "Rifa Externa"
        )
        // Admin A has 1 PENDING seller + 1 COLLECTED rotator
        val sellerA1 = com.example.data.local.UserEntity(
            id = "vend_A1",
            tenantId = internalTenant,
            username = "va1",
            fullName = "Vendedor A1",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "adm_A",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        val rotatorA2 = com.example.data.local.UserEntity(
            id = "rot_A2",
            tenantId = internalTenant,
            username = "ra2",
            fullName = "Rotador A2",
            role = com.example.data.local.UserRole.ROTATOR.name,
            administratorId = "adm_A",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        // Admin B has 1 COLLECTED seller (0 modified, 1 skipped)
        val sellerB1 = com.example.data.local.UserEntity(
            id = "vend_B1",
            tenantId = internalTenant,
            username = "vb1",
            fullName = "Vendedor B1",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "adm_B",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = false
        )
        // External seller (must be excluded from both modification and notifications)
        val sellerExt = com.example.data.local.UserEntity(
            id = "vend_ext",
            tenantId = externalTenant,
            username = "vext",
            fullName = "Vendedor Externo",
            role = com.example.data.local.UserRole.SELLER.name,
            administratorId = "adm_ext",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "123456",
            isExternalRental = true
        )

        val boothA1 = com.example.data.local.BoothEntity(
            id = "b_A1", tenantId = internalTenant, adminId = "adm_A", raffleName = "La Diaria",
            name = "Puesto A1", location = "Norte", assignedSellerId = "vend_A1",
            salesLimit = 5000.0, baselineSalesLimit = 5000.0, permittedDrawIdsCsv = "draw_am", isExternalRental = false
        )
        val boothA2 = com.example.data.local.BoothEntity(
            id = "b_A2", tenantId = internalTenant, adminId = "adm_A", raffleName = "La Diaria",
            name = "Puesto A2", location = "Norte 2", assignedSellerId = "rot_A2",
            salesLimit = 5000.0, baselineSalesLimit = 5000.0, permittedDrawIdsCsv = "draw_am", isExternalRental = false
        )
        val boothB1 = com.example.data.local.BoothEntity(
            id = "b_B1", tenantId = internalTenant, adminId = "adm_B", raffleName = "La Diaria",
            name = "Puesto B1", location = "Sur", assignedSellerId = "vend_B1",
            salesLimit = 5000.0, baselineSalesLimit = 5000.0, permittedDrawIdsCsv = "draw_am", isExternalRental = false
        )
        val boothExt = com.example.data.local.BoothEntity(
            id = "b_ext", tenantId = externalTenant, adminId = "adm_ext", raffleName = "Rifa Externa",
            name = "Puesto Ext", location = "Ext", assignedSellerId = "vend_ext",
            salesLimit = 5000.0, baselineSalesLimit = 5000.0, permittedDrawIdsCsv = "draw_ext_am", isExternalRental = true
        )

        val drawAm = com.example.data.local.DrawEntity(
            id = "draw_am", tenantId = internalTenant, name = "Mañana 11AM",
            cutoffTime = "11:00", payoutMultiplier = 80.0, winningNumber = "07", isClosed = true, colorHex = 0xFF0F6B7A
        )
        val drawExt = com.example.data.local.DrawEntity(
            id = "draw_ext_am", tenantId = externalTenant, name = "Mañana 11AM",
            cutoffTime = "11:00", payoutMultiplier = 80.0, winningNumber = "07", isClosed = true, colorHex = 0xFF0F6B7A
        )

        fun sale(tenantId: String, drawId: String, boothId: String, sellerId: String, num: String, amt: Double, qr: String) =
            TicketSaleEntity(
                tenantId = tenantId, drawId = drawId, boothId = boothId, sellerId = sellerId,
                customerNameEnc = "", customerPhoneEnc = "", number = num, amount = amt,
                paymentMethod = "CASH", qrCodeHash = qr, physicalPrinted = false,
                shiftState = com.example.data.local.ShiftAccountingState.CLOSED_RECEIVABLE.name,
                isVoided = false, createdAt = pastDateMillis - 2 * 3600_000L
            )

        val tickets = listOf(
            sale(internalTenant, "draw_am", "b_A1", "vend_A1", "33", 20.0, "Q1"),
            sale(internalTenant, "draw_am", "b_A2", "rot_A2", "33", 25.0, "Q2"),
            sale(internalTenant, "draw_am", "b_B1", "vend_B1", "33", 10.0, "Q3"),
            sale(externalTenant, "draw_ext_am", "b_ext", "vend_ext", "33", 50.0, "Q4")
        )

        val existingSnapshots = listOf(
            // Admin A - Seller A1: PENDING -> MUST BE MODIFIED
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_am_b_A1_vend_A1_$pastDayKey", tenantId = internalTenant, drawId = "draw_am",
                drawName = "Mañana 11AM", drawColorHex = 0xFF0F6B7A, cutoffTime = "11:00", payoutMultiplier = 80.0,
                raffleName = "La Diaria", boothId = "b_A1", boothName = "Puesto A1",
                adminId = "adm_A", adminName = "Admin Norte", sellerId = "vend_A1", sellerName = "Vendedor A1",
                sellerRole = com.example.data.local.UserRole.SELLER.name, shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L, totalSold = 20.0, playCount = 1,
                winningNumber = "07", equivalentPrize = 0.0,
                collectionStatus = com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_PENDING
            ),
            // Admin A - Rotator A2: COLLECTED -> MUST NOT BE MODIFIED (counted as skipped for Admin A)
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_am_b_A2_rot_A2_$pastDayKey", tenantId = internalTenant, drawId = "draw_am",
                drawName = "Mañana 11AM", drawColorHex = 0xFF0F6B7A, cutoffTime = "11:00", payoutMultiplier = 80.0,
                raffleName = "La Diaria", boothId = "b_A2", boothName = "Puesto A2",
                adminId = "adm_A", adminName = "Admin Norte", sellerId = "rot_A2", sellerName = "Rotador A2",
                sellerRole = com.example.data.local.UserRole.ROTATOR.name, shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L, totalSold = 25.0, playCount = 1,
                winningNumber = "07", equivalentPrize = 0.0,
                collectionStatus = com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_COLLECTED
            ),
            // Admin B - Seller B1: COLLECTED -> MUST NOT BE MODIFIED (counted as skipped for Admin B)
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_am_b_B1_vend_B1_$pastDayKey", tenantId = internalTenant, drawId = "draw_am",
                drawName = "Mañana 11AM", drawColorHex = 0xFF0F6B7A, cutoffTime = "11:00", payoutMultiplier = 80.0,
                raffleName = "La Diaria", boothId = "b_B1", boothName = "Puesto B1",
                adminId = "adm_B", adminName = "Admin Sur", sellerId = "vend_B1", sellerName = "Vendedor B1",
                sellerRole = com.example.data.local.UserRole.SELLER.name, shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L, totalSold = 10.0, playCount = 1,
                winningNumber = "07", equivalentPrize = 0.0,
                collectionStatus = com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_COLLECTED
            ),
            // External seller: PENDING -> MUST NOT BE MODIFIED (external!)
            com.example.data.local.FinishedDrawRecordEntity(
                id = "draw_ext_am_b_ext_vend_ext_$pastDayKey", tenantId = externalTenant, drawId = "draw_ext_am",
                drawName = "Mañana 11AM", drawColorHex = 0xFF0F6B7A, cutoffTime = "11:00", payoutMultiplier = 80.0,
                raffleName = "Rifa Externa", boothId = "b_ext", boothName = "Puesto Ext",
                adminId = "adm_ext", adminName = "Admin Externo", sellerId = "vend_ext", sellerName = "Vendedor Externo",
                sellerRole = com.example.data.local.UserRole.SELLER.name, shiftDayKey = pastDayKey,
                shiftDateMillis = pastDateMillis - 2 * 3600_000L, totalSold = 50.0, playCount = 1,
                winningNumber = "07", equivalentPrize = 0.0,
                collectionStatus = com.example.data.repository.FinishedDrawSnapshotBuilder.STATUS_PENDING
            )
        )

        val allUsers = listOf(owner, adminA, adminB, adminExt, sellerA1, rotatorA2, sellerB1, sellerExt)

        val outcome = com.example.data.repository.FinishedDrawSnapshotBuilder.applyOwnerWinningNumberModification(
            declaredDraw = drawAm,
            winningNumber = "33",
            targetDayKey = pastDayKey,
            allDraws = listOf(drawAm, drawExt),
            allBooths = listOf(boothA1, boothA2, boothB1, boothExt),
            allUsers = allUsers,
            allTickets = tickets,
            existingSnapshots = existingSnapshots,
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        // ONLY Seller A1 (internal + PENDING) was modified! Collected & external untouched!
        assertEquals(1, outcome.updatedPendingRecords.size)
        assertEquals(1, outcome.totalModifiedPendingCount)
        assertEquals(2, outcome.totalSkippedNonPendingCount)
        val modifiedRec = outcome.updatedPendingRecords.single()
        assertEquals("vend_A1", modifiedRec.sellerId)
        assertEquals("33", modifiedRec.winningNumber)
        assertEquals(1600.0, modifiedRec.equivalentPrize, 0.001) // 20 * 80x

        // Build per-Administrator notifications (internal admins ONLY)
        val notifications = com.example.data.repository.FinishedDrawSnapshotBuilder.buildAdminModificationNotifications(
            owner = owner,
            draw = drawAm,
            dailyIdentifier = "SRT-20261124-TEST",
            drawDateKey = pastDayKey,
            drawDateMillis = pastDateMillis,
            previousWinningNumber = "07",
            newWinningNumber = "33",
            outcome = outcome,
            allUsers = allUsers,
            serverNowMillis = nowMillis
        )

        // 2 internal admins notified; external admin NOT notified
        assertEquals(2, notifications.size)
        assertTrue(notifications.none { it.adminId == "adm_ext" })

        val notifA = notifications.first { it.adminId == "adm_A" }
        assertEquals("Mañana 11AM", notifA.drawName)
        assertEquals(pastDayKey, notifA.drawDateKey)
        assertEquals("07", notifA.previousWinningNumber)
        assertEquals("33", notifA.newWinningNumber)
        assertEquals(1, notifA.modifiedCount)
        assertEquals(1, notifA.skippedNonPendingCount)

        val notifB = notifications.first { it.adminId == "adm_B" }
        assertEquals(0, notifB.modifiedCount)
        assertEquals(1, notifB.skippedNonPendingCount)
    }

    @Test
    fun executiveWinnersPickerSortsAscendingAndSelectsMostRecentlyFinishedDraw() {
        val drawNight = com.example.data.local.DrawEntity(
            id = "d_night", tenantId = "t1", name = "Noche 9PM",
            cutoffTime = "21:00", colorHex = 0xFF6B3FA0
        )
        val drawMorning = com.example.data.local.DrawEntity(
            id = "d_morning", tenantId = "t1", name = "Mañana 11AM",
            cutoffTime = "11:00", colorHex = 0xFF0F6B7A
        )
        val drawAfternoon = com.example.data.local.DrawEntity(
            id = "d_afternoon", tenantId = "t1", name = "Tarde 3PM",
            cutoffTime = "15:00", colorHex = 0xFFC9962B
        )
        val drawLate = com.example.data.local.DrawEntity(
            id = "d_late", tenantId = "t1", name = "Cierre 11:30PM",
            cutoffTime = "23:30", colorHex = 0xFF0F9D68
        )

        val sorted = com.example.ui.screens.ExecutiveDrawPickerHelper.sortByCutoffAscending(
            listOf(drawNight, drawLate, drawAfternoon, drawMorning)
        )
        assertEquals(listOf("d_morning", "d_afternoon", "d_night", "d_late"), sorted.map { it.id })

        fun timeToday(hour: Int, minute: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // At 15:45 -> 15:00 just finished
        assertEquals(
            "d_afternoon",
            com.example.ui.screens.ExecutiveDrawPickerHelper.selectMostRecentlyFinishedDraw(sorted, timeToday(15, 45))?.id
        )
        // At 11:05 -> 11:00 just finished
        assertEquals(
            "d_morning",
            com.example.ui.screens.ExecutiveDrawPickerHelper.selectMostRecentlyFinishedDraw(sorted, timeToday(11, 5))?.id
        )
        // At 23:45 -> 23:30 just finished
        assertEquals(
            "d_late",
            com.example.ui.screens.ExecutiveDrawPickerHelper.selectMostRecentlyFinishedDraw(sorted, timeToday(23, 45))?.id
        )
        // At 08:30 (before first draw of today) -> wraps around to 23:30 (last finished draw)
        assertEquals(
            "d_late",
            com.example.ui.screens.ExecutiveDrawPickerHelper.selectMostRecentlyFinishedDraw(sorted, timeToday(8, 30))?.id
        )
    }

    @Test
    fun dailyDrawFinishedRuleBlocksActiveAndFutureDraws() {
        val tz = java.util.TimeZone.getDefault()
        val nowMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayKey = "2026-11-26"
        val yesterdayKey = "2026-11-25"
        val tomorrowKey = "2026-11-27"

        // Past date -> always finished
        assertTrue(com.example.data.repository.DailyDrawRegistryBuilder.isDrawFinishedForDate(yesterdayKey, "21:00", nowMillis, tz))
        // Future date -> never finished
        assertFalse(com.example.data.repository.DailyDrawRegistryBuilder.isDrawFinishedForDate(tomorrowKey, "11:00", nowMillis, tz))
        // Today before cutoff (15:00 > 14:30) -> NOT finished
        assertFalse(com.example.data.repository.DailyDrawRegistryBuilder.isDrawFinishedForDate(todayKey, "15:00", nowMillis, tz))
        // Today past cutoff (11:00 <= 14:30) -> finished
        assertTrue(com.example.data.repository.DailyDrawRegistryBuilder.isDrawFinishedForDate(todayKey, "11:00", nowMillis, tz))

        // Live status evaluation
        val activeEntry = com.example.data.local.DailyDrawRegistryEntity(
            id = "d_3pm_$todayKey", dailyIdentifier = "SRT-1", tenantId = "t1",
            drawId = "d_3pm", drawName = "Tarde 3PM", drawColorHex = 0xFFC9962B,
            cutoffTime = "15:00", payoutMultiplier = 80.0, maxTotalRiskCap = 20000.0,
            drawDateKey = todayKey, drawDateMillis = nowMillis, winningNumber = null, status = "ACTIVO"
        )
        assertEquals(
            com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE,
            com.example.data.repository.DailyDrawRegistryBuilder.effectiveStatusOf(activeEntry, nowMillis, tz)
        )
        val closedEntry = activeEntry.copy(id = "d_11am_$todayKey", cutoffTime = "11:00", status = "ACTIVO")
        assertEquals(
            com.example.data.repository.DailyDrawRegistryBuilder.STATUS_CLOSED,
            com.example.data.repository.DailyDrawRegistryBuilder.effectiveStatusOf(closedEntry, nowMillis, tz)
        )
        val declaredEntry = closedEntry.copy(winningNumber = "42", status = "DECLARADO")
        assertEquals(
            com.example.data.repository.DailyDrawRegistryBuilder.STATUS_DECLARED,
            com.example.data.repository.DailyDrawRegistryBuilder.effectiveStatusOf(declaredEntry, nowMillis, tz)
        )
    }

    @Test
    fun drawActiveOnCurrentDateRuleEnforcesActiveAndTodayOnly() {
        val tz = java.util.TimeZone.getDefault()
        val nowMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayKey = "2026-11-26"
        val yesterdayKey = "2026-11-25"

        val activeDraw = com.example.data.local.DrawEntity(
            id = "d_pm", tenantId = "t1", name = "Tarde 3PM",
            cutoffTime = "15:00", colorHex = 0xFFC9962B, isClosed = false, winningNumber = null
        )
        val closedByTimeDraw = activeDraw.copy(id = "d_am", name = "Mañana 11AM", cutoffTime = "11:00")
        val manuallyClosedDraw = activeDraw.copy(isClosed = true)
        val declaredWinnerDraw = activeDraw.copy(winningNumber = "07")

        // Active draw on current date -> allowed for Owner
        assertTrue(com.example.data.repository.DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(activeDraw, nowMillis, todayKey, tz))
        // Different date (past) -> blocked
        assertFalse(com.example.data.repository.DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(activeDraw, nowMillis, yesterdayKey, tz))
        // Past cutoff today -> blocked
        assertFalse(com.example.data.repository.DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(closedByTimeDraw, nowMillis, todayKey, tz))
        // Manually closed -> blocked
        assertFalse(com.example.data.repository.DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(manuallyClosedDraw, nowMillis, todayKey, tz))
        // Winner already declared -> blocked
        assertFalse(com.example.data.repository.DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(declaredWinnerDraw, nowMillis, todayKey, tz))
    }

    @Test
    fun drawNeitherFinishedNorDeclaredIsAlwaysActiveAndAutoGeneratedStartsActive() {
        val tz = java.util.TimeZone.getDefault()
        // 2026-11-26 14:45:00 (only 15 minutes before 15:00 cutoff -> "closing soon", NOT finished!)
        val nowMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 14, 45, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayKey = "2026-11-26"

        val closingSoonDraw = com.example.data.local.DrawEntity(
            id = "d_3pm", tenantId = "t1", name = "Tarde 3PM",
            cutoffTime = "15:00", colorHex = 0xFFC9962B,
            isClosed = false, isAutoBlocked = false, winningNumber = null
        )
        // Within 30 min of cutoff, NOT finished and NOT declared -> MUST be ACTIVO
        assertEquals(
            com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE,
            com.example.data.repository.DailyDrawRegistryBuilder.effectiveDrawStatus(closingSoonDraw, nowMillis, null, todayKey, tz)
        )
        assertEquals(
            "ACTIVO",
            com.example.data.repository.DailyDrawRegistryBuilder.statusDisplayLabel(
                com.example.data.repository.DailyDrawRegistryBuilder.effectiveDrawStatus(closingSoonDraw, nowMillis, null, todayKey, tz)
            )
        )

        // Even if auto-blocked by risk cap before cutoff, it is NOT finished and NOT declared -> ACTIVO
        val autoBlockedBeforeCutoff = closingSoonDraw.copy(isAutoBlocked = true)
        assertEquals(
            com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE,
            com.example.data.repository.DailyDrawRegistryBuilder.computeStatusForToday(autoBlockedBeforeCutoff, null, nowMillis, tz)
        )
        assertEquals(
            com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE,
            com.example.data.repository.DailyDrawRegistryBuilder.effectiveDrawStatus(autoBlockedBeforeCutoff, nowMillis, null, todayKey, tz)
        )

        // Auto-generated fresh daily record for today starts as ACTIVO even if DrawEntity had stale prior-day isClosed=true
        val stalePriorDayDraw = closingSoonDraw.copy(isClosed = true, winningNumber = "42")
        val yesterdayEntry = com.example.data.local.DailyDrawRegistryEntity(
            id = "d_3pm_2026-11-25", dailyIdentifier = "SRT-20261125-AAAA", tenantId = "t1",
            drawId = "d_3pm", drawName = "Tarde 3PM", drawColorHex = 0xFFC9962B,
            cutoffTime = "15:00", payoutMultiplier = 80.0, maxTotalRiskCap = 20000.0,
            drawDateKey = "2026-11-25", drawDateMillis = nowMillis - 86_400_000L,
            winningNumber = "42", status = com.example.data.repository.DailyDrawRegistryBuilder.STATUS_DECLARED
        )
        val generated = com.example.data.repository.DailyDrawRegistryBuilder.buildEntriesToUpsert(
            tenantId = "t1",
            draws = listOf(stalePriorDayDraw),
            existingEntries = listOf(yesterdayEntry),
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        val todayEntry = generated.single { it.drawDateKey == todayKey }
        assertEquals(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE, todayEntry.status)
        assertEquals(null, todayEntry.winningNumber)
        assertEquals(null, todayEntry.declaredByName)
        assertTrue(
            com.example.data.repository.DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                draw = stalePriorDayDraw,
                serverNowMillis = nowMillis,
                targetDateKey = todayKey,
                timeZone = tz,
                todayRegistryEntry = todayEntry
            )
        )

        // Status label consistency
        assertEquals("ACTIVO", com.example.data.repository.DailyDrawRegistryBuilder.statusDisplayLabel(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_ACTIVE))
        assertEquals("FINALIZADO", com.example.data.repository.DailyDrawRegistryBuilder.statusDisplayLabel(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_CLOSED))
        assertEquals("DECLARADO", com.example.data.repository.DailyDrawRegistryBuilder.statusDisplayLabel(com.example.data.repository.DailyDrawRegistryBuilder.STATUS_DECLARED))
    }

    @Test
    fun drawDeletionDeniedWhenInternalOrExternalSellerOrRotatorHasSales() {
        val internalSeller = com.example.data.local.UserEntity(
            id = "u_int_sel", tenantId = com.example.security.SecurityConstants.TENANT_INTERNAL,
            username = "int_sel", fullName = "Vendedor Interno",
            role = com.example.data.local.UserRole.SELLER.name,
            passwordHash = "h", passwordSalt = "s", twoFactorCode = "0000",
            isExternalRental = false
        )
        val internalRotator = com.example.data.local.UserEntity(
            id = "u_int_rot", tenantId = com.example.security.SecurityConstants.TENANT_INTERNAL,
            username = "int_rot", fullName = "Rotador Interno",
            role = com.example.data.local.UserRole.ROTATOR.name,
            passwordHash = "h", passwordSalt = "s", twoFactorCode = "0000",
            isExternalRental = false
        )
        val externalSeller = com.example.data.local.UserEntity(
            id = "u_ext_sel", tenantId = "tenant_ext_1",
            username = "ext_sel", fullName = "Vendedor Externo",
            role = com.example.data.local.UserRole.SELLER.name,
            passwordHash = "h", passwordSalt = "s", twoFactorCode = "0000",
            isExternalRental = true
        )
        val externalRotator = com.example.data.local.UserEntity(
            id = "u_ext_rot", tenantId = "tenant_ext_1",
            username = "ext_rot", fullName = "Rotador Externo",
            role = com.example.data.local.UserRole.ROTATOR.name,
            passwordHash = "h", passwordSalt = "s", twoFactorCode = "0000",
            isExternalRental = true
        )
        val users = listOf(internalSeller, internalRotator, externalSeller, externalRotator)

        fun makeTicket(drawId: String, seller: com.example.data.local.UserEntity) = TicketSaleEntity(
            tenantId = seller.tenantId,
            drawId = drawId,
            boothId = "b1",
            sellerId = seller.id,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "12",
            amount = 20.0,
            paymentMethod = "CASH",
            qrCodeHash = "QR_${drawId}_${seller.id}",
            physicalPrinted = false
        )

        fun makeFinished(drawId: String, seller: com.example.data.local.UserEntity) =
            com.example.data.local.FinishedDrawRecordEntity(
                id = "${drawId}_b1_${seller.id}_2026-11-26",
                tenantId = seller.tenantId,
                drawId = drawId,
                drawName = "Sorteo Test",
                drawColorHex = 0xFF0F6B7A,
                cutoffTime = "15:00",
                payoutMultiplier = 80.0,
                raffleName = "Rifa",
                boothId = "b1",
                boothName = "Puesto 1",
                adminId = "a1",
                adminName = "Admin",
                sellerId = seller.id,
                sellerName = seller.fullName,
                sellerRole = seller.role,
                shiftDayKey = "2026-11-26",
                shiftDateMillis = 1_700_000_000_000L,
                totalSold = 50.0,
                playCount = 2
            )

        // 1. No sales for draw_clean (only sales for another draw) -> ALLOW deletion
        val cleanResult = com.example.data.repository.DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
            drawId = "draw_clean",
            allTickets = listOf(makeTicket("draw_other", internalSeller)),
            allFinishedRecords = listOf(makeFinished("draw_other", externalRotator)),
            allUsers = users
        )
        assertTrue(cleanResult.canDelete)
        assertEquals(0, cleanResult.totalSalesRecords)

        // 2. Internal seller ticket exists -> DENY deletion
        val intSellerResult = com.example.data.repository.DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
            drawId = "draw_target",
            allTickets = listOf(makeTicket("draw_target", internalSeller)),
            allFinishedRecords = emptyList(),
            allUsers = users
        )
        assertFalse(intSellerResult.canDelete)
        assertEquals(1, intSellerResult.internalTicketCount)

        // 3. Internal rotator ticket exists -> DENY deletion
        val intRotatorResult = com.example.data.repository.DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
            drawId = "draw_target",
            allTickets = listOf(makeTicket("draw_target", internalRotator)),
            allFinishedRecords = emptyList(),
            allUsers = users
        )
        assertFalse(intRotatorResult.canDelete)
        assertEquals(1, intRotatorResult.internalTicketCount)

        // 4. External seller ticket exists -> DENY deletion
        val extSellerResult = com.example.data.repository.DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
            drawId = "draw_target",
            allTickets = listOf(makeTicket("draw_target", externalSeller)),
            allFinishedRecords = emptyList(),
            allUsers = users
        )
        assertFalse(extSellerResult.canDelete)
        assertEquals(1, extSellerResult.externalTicketCount)

        // 5. External rotator historical finished sales record exists (even with 0 active tickets) -> DENY deletion
        val extRotatorFinishedResult = com.example.data.repository.DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
            drawId = "draw_target",
            allTickets = emptyList(),
            allFinishedRecords = listOf(makeFinished("draw_target", externalRotator)),
            allUsers = users
        )
        assertFalse(extRotatorFinishedResult.canDelete)
        assertEquals(1, extRotatorFinishedResult.externalFinishedRecordCount)
    }

    @Test
    fun duplicateDrawCutoffTimeIsRejectedAndNormalized() {
        val existingDraws = listOf(
            com.example.data.local.DrawEntity(
                id = "d_am", tenantId = "t1", name = "Sorteo Mañana",
                cutoffTime = "09:00", colorHex = 0xFF0F6B7A
            ),
            com.example.data.local.DrawEntity(
                id = "d_pm", tenantId = "t1", name = "Sorteo Tarde",
                cutoffTime = "15:00", colorHex = 0xFFC9962B
            ),
            com.example.data.local.DrawEntity(
                id = "d_night", tenantId = "t1", name = "Sorteo Noche",
                cutoffTime = "18:00", colorHex = 0xFF6B3FA0
            )
        )

        // Exact duplicate cutoff time -> conflict found
        assertEquals(
            "d_pm",
            com.example.data.repository.DailyDrawRegistryBuilder.findDrawWithSameCutoffTime("15:00", existingDraws)?.id
        )
        // Equivalent unpadded hour ("9:00" == "09:00") -> conflict found
        assertEquals(
            "d_am",
            com.example.data.repository.DailyDrawRegistryBuilder.findDrawWithSameCutoffTime("9:00", existingDraws)?.id
        )
        // Unique cutoff time -> allowed (null conflict)
        assertEquals(
            null,
            com.example.data.repository.DailyDrawRegistryBuilder.findDrawWithSameCutoffTime("17:30", existingDraws)
        )
        // Editing the same draw keeps its own cutoff time allowed
        assertEquals(
            null,
            com.example.data.repository.DailyDrawRegistryBuilder.findDrawWithSameCutoffTime("15:00", existingDraws, excludeDrawId = "d_pm")
        )
        // Editing a draw to collide with a different draw -> conflict found
        assertEquals(
            "d_night",
            com.example.data.repository.DailyDrawRegistryBuilder.findDrawWithSameCutoffTime("18:00", existingDraws, excludeDrawId = "d_pm")?.id
        )

        // Default active cutoff time skips already-used "18:00"
        val tz = java.util.TimeZone.getDefault()
        val noonMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val suggested = com.example.data.repository.DailyDrawRegistryBuilder.defaultActiveCutoffTime(
            serverNowMillis = noonMillis,
            usedCutoffs = existingDraws.map { it.cutoffTime }.toSet(),
            timeZone = tz
        )
        assertEquals("18:30", suggested)
    }

    @Test
    fun dynamicBoothCapRuleCalculatesLastThreeSameNameAverageWith5000Floor() {
        val drawMorning = com.example.data.local.DrawEntity(
            id = "d_am", tenantId = "t1", name = "Sorteo Mañana",
            cutoffTime = "11:00", colorHex = 0xFF0F6B7A
        )
        val drawNight = com.example.data.local.DrawEntity(
            id = "d_pm", tenantId = "t1", name = "Sorteo Noche",
            cutoffTime = "21:00", colorHex = 0xFF6B3FA0
        )

        fun finishedRec(
            id: String,
            boothId: String,
            drawId: String,
            drawName: String,
            dayKey: String,
            dateMillis: Long,
            totalSold: Double,
            sellerId: String = "seller_1"
        ) = com.example.data.local.FinishedDrawRecordEntity(
            id = id,
            tenantId = "t1",
            drawId = drawId,
            drawName = drawName,
            drawColorHex = 0xFF0F6B7A,
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            raffleName = "Rifa Principal",
            boothId = boothId,
            boothName = "Puesto Centro",
            adminId = "admin_1",
            adminName = "Admin Uno",
            sellerId = sellerId,
            sellerName = "Vendedor $sellerId",
            sellerRole = "SELLER",
            shiftDayKey = dayKey,
            shiftDateMillis = dateMillis,
            totalSold = totalSold,
            playCount = 10,
            winningNumber = "25",
            equivalentPrize = 0.0,
            collectionStatus = "COLLECTED"
        )

        // 1. Zero finished draws (avg = 0 < 1,000) -> tier 5,000.0
        val emptyEval = com.example.data.repository.DynamicBoothCapCalculator.evaluateDrawForBooth(
            boothId = "booth_1",
            draw = drawMorning,
            finishedRecords = emptyList()
        )
        assertEquals(0, emptyEval.sampleCount)
        assertEquals(0.0, emptyEval.sumOfLastDraws, 0.01)
        assertEquals(5000.0, emptyEval.adjustedDynamicCap, 0.01)

        // 2. Average = 3,000 (3000 + 3000 + 3000 -> avg 3000, tier [3,000..4,000)) -> adjusted to 12,000.0
        val lowRecords = listOf(
            finishedRec("r1", "booth_1", "d_am", "Sorteo Mañana", "2026-11-20", 1000L, 3000.0),
            finishedRec("r2", "booth_1", "d_am", "Sorteo Mañana", "2026-11-21", 2000L, 3000.0),
            finishedRec("r3", "booth_1", "d_am", "Sorteo Mañana", "2026-11-22", 3000L, 3000.0)
        )
        val lowEval = com.example.data.repository.DynamicBoothCapCalculator.evaluateDrawForBooth(
            boothId = "booth_1",
            draw = drawMorning,
            finishedRecords = lowRecords
        )
        assertEquals(3, lowEval.sampleCount)
        assertEquals(9000.0, lowEval.sumOfLastDraws, 0.01)
        assertEquals(3000.0, lowEval.averageAmount, 0.01)
        assertEquals(12000.0, lowEval.adjustedDynamicCap, 0.01)

        // 3. 4 draws of same name (2000, 6000, 9000, 12000), plus same-day seller+rotator split on day 4,
        //    plus unrelated draw name and unrelated booth -> takes last 3 = (6000 + 9000 + 12000) / 3 = 9000.0 (> 7,000 -> 50,000.0)
        val richRecords = listOf(
            finishedRec("old", "booth_1", "d_am", "Sorteo Mañana", "2026-11-20", 1000L, 2000.0),
            finishedRec("d2", "booth_1", "d_am", "Sorteo Mañana", "2026-11-21", 2000L, 6000.0),
            finishedRec("d3", "booth_1", "d_am", "sorteo mañana", "2026-11-22", 3000L, 9000.0),
            // Same date split across seller + rotator = 1 draw occurrence totaling 12000
            finishedRec("d4_seller", "booth_1", "d_am", "Sorteo Mañana", "2026-11-23", 4000L, 7500.0, sellerId = "seller_1"),
            finishedRec("d4_rotator", "booth_1", "d_am", "Sorteo Mañana", "2026-11-23", 4000L, 4500.0, sellerId = "rotator_1"),
            // Different draw name -> ignored for Sorteo Mañana
            finishedRec("other_draw", "booth_1", "d_pm", "Sorteo Noche", "2026-11-24", 5000L, 50000.0),
            // Different booth -> ignored for booth_1
            finishedRec("other_booth", "booth_2", "d_am", "Sorteo Mañana", "2026-11-24", 5000L, 80000.0)
        )
        val highEval = com.example.data.repository.DynamicBoothCapCalculator.evaluateDrawForBooth(
            boothId = "booth_1",
            draw = drawMorning,
            finishedRecords = richRecords
        )
        assertEquals(3, highEval.sampleCount)
        assertEquals(27000.0, highEval.sumOfLastDraws, 0.01)
        assertEquals(9000.0, highEval.averageAmount, 0.01)
        assertEquals(50000.0, highEval.adjustedDynamicCap, 0.01)

        // 4. applyDynamicCapsIfChanged updates CapMode.DYNAMIC booth and ignores CapMode.STATIC booth
        val dynamicBooth = com.example.data.local.BoothEntity(
            id = "booth_1",
            tenantId = "t1",
            adminId = "admin_1",
            raffleId = "r1",
            raffleName = "Rifa Principal",
            name = "Puesto Centro",
            location = "Centro",
            assignedSellerId = "seller_1",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            isLimitTemporary = true,
            permittedDrawIdsCsv = "d_am,d_pm",
            drawSalesLimitsCsv = "d_am:5000.0,d_pm:5000.0",
            capMode = com.example.data.local.CapMode.DYNAMIC.name,
            salesRegime = com.example.data.local.SalesRegime.CONDITIONAL.name
        )
        val updatedDynamic = com.example.data.repository.DynamicBoothCapCalculator.applyDynamicCapsIfChanged(
            booth = dynamicBooth,
            tenantDraws = listOf(drawMorning, drawNight),
            finishedRecords = richRecords,
            clearTemporaryFlag = true
        )
        assertTrue(updatedDynamic != null)
        assertEquals(50000.0, updatedDynamic!!.localSalesCapForDraw("d_am"), 0.01)
        assertEquals(50000.0, updatedDynamic.localSalesCapForDraw("d_pm"), 0.01)
        assertFalse(updatedDynamic.isLimitTemporary)

        // Static booth is never overwritten by dynamic recalculation
        val staticBooth = dynamicBooth.copy(capMode = com.example.data.local.CapMode.STATIC.name)
        val updatedStatic = com.example.data.repository.DynamicBoothCapCalculator.applyDynamicCapsIfChanged(
            booth = staticBooth,
            tenantDraws = listOf(drawMorning, drawNight),
            finishedRecords = richRecords,
            clearTemporaryFlag = true
        )
        assertEquals(null, updatedStatic)
    }

    @Test
    fun tieredDynamicPrizeCapCoversAllNineBracketsAndBoundaries() {
        val resolve = com.example.data.repository.DynamicBoothCapCalculator::resolveTieredDynamicPrizeCap
        // Tier 1: < 1,000 -> 5,000
        assertEquals(5000.0, resolve(0.0), 0.01)
        assertEquals(5000.0, resolve(450.0), 0.01)
        assertEquals(5000.0, resolve(999.99), 0.01)
        // Tier 2: 1,000 .. < 1,500 -> 6,500
        assertEquals(6500.0, resolve(1000.0), 0.01)
        assertEquals(6500.0, resolve(1250.0), 0.01)
        assertEquals(6500.0, resolve(1499.99), 0.01)
        // Tier 3: 1,500 .. < 2,000 -> 8,500
        assertEquals(8500.0, resolve(1500.0), 0.01)
        assertEquals(8500.0, resolve(1750.0), 0.01)
        assertEquals(8500.0, resolve(1999.99), 0.01)
        // Tier 4: 2,000 .. < 2,500 -> 9,000
        assertEquals(9000.0, resolve(2000.0), 0.01)
        assertEquals(9000.0, resolve(2250.0), 0.01)
        assertEquals(9000.0, resolve(2499.99), 0.01)
        // Tier 5: 2,500 .. < 3,000 -> 10,500
        assertEquals(10500.0, resolve(2500.0), 0.01)
        assertEquals(10500.0, resolve(2750.0), 0.01)
        assertEquals(10500.0, resolve(2999.99), 0.01)
        // Tier 6: 3,000 .. < 4,000 -> 12,000
        assertEquals(12000.0, resolve(3000.0), 0.01)
        assertEquals(12000.0, resolve(3500.0), 0.01)
        assertEquals(12000.0, resolve(3999.99), 0.01)
        // Tier 7: 4,000 .. < 5,000 -> 15,000
        assertEquals(15000.0, resolve(4000.0), 0.01)
        assertEquals(15000.0, resolve(4500.0), 0.01)
        assertEquals(15000.0, resolve(4999.99), 0.01)
        // Tier 8: 5,000 .. < 7,000 -> 18,000
        assertEquals(18000.0, resolve(5000.0), 0.01)
        assertEquals(18000.0, resolve(6200.0), 0.01)
        assertEquals(18000.0, resolve(6999.99), 0.01)
        // Tier 9: >= 7,000 -> 50,000
        assertEquals(50000.0, resolve(7000.0), 0.01)
        assertEquals(50000.0, resolve(12000.0), 0.01)
    }

    @Test
    fun dailyAutomaticDynamicCapRolloverUpdatesAllDynamicBooths() {
        val tz = java.util.TimeZone.getDefault()
        val dayNov26 = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 8, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayNov27 = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 27, 0, 5, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 1. Daily validation due on first run and on next calendar day, not twice on the same day
        assertTrue(com.example.data.repository.DynamicBoothCapCalculator.isDailyValidationDue("", dayNov26, tz))
        assertFalse(com.example.data.repository.DynamicBoothCapCalculator.isDailyValidationDue("2026-11-26", dayNov26, tz))
        assertTrue(com.example.data.repository.DynamicBoothCapCalculator.isDailyValidationDue("2026-11-26", dayNov27, tz))

        // 2. Batch rollover across multiple tenants & booths
        val drawT1 = com.example.data.local.DrawEntity(
            id = "d1", tenantId = "t1", name = "Sorteo Mediodía", cutoffTime = "12:00", colorHex = 0xFF0F6B7A
        )
        val drawT2 = com.example.data.local.DrawEntity(
            id = "d2", tenantId = "t2", name = "Sorteo Tarde", cutoffTime = "15:00", colorHex = 0xFFC9962B
        )
        val dynBoothTemp = com.example.data.local.BoothEntity(
            id = "b1", tenantId = "t1", adminId = "a1", raffleId = "r1", raffleName = "Rifa 1",
            name = "Puesto 1", location = "Loc 1", assignedSellerId = "s1",
            salesLimit = 500.0, baselineSalesLimit = 500.0, isLimitTemporary = true,
            permittedDrawIdsCsv = "d1", drawSalesLimitsCsv = "d1:15000.0",
            capMode = com.example.data.local.CapMode.DYNAMIC.name,
            salesRegime = com.example.data.local.SalesRegime.CONDITIONAL.name
        )
        val dynBoothT2 = com.example.data.local.BoothEntity(
            id = "b2", tenantId = "t2", adminId = "a2", raffleId = "r2", raffleName = "Rifa 2",
            name = "Puesto 2", location = "Loc 2", assignedSellerId = "s2",
            salesLimit = 500.0, baselineSalesLimit = 500.0, isLimitTemporary = false,
            permittedDrawIdsCsv = "d2", drawSalesLimitsCsv = "d2:5000.0",
            capMode = com.example.data.local.CapMode.DYNAMIC.name,
            salesRegime = com.example.data.local.SalesRegime.CONDITIONAL.name
        )
        val staticBooth = dynBoothT2.copy(
            id = "b3", capMode = com.example.data.local.CapMode.STATIC.name
        )

        // b1 avg = 2,400 -> tier [2,000..2,500) -> 10,000.0
        val recT1 = listOf(
            com.example.data.local.FinishedDrawRecordEntity(
                id = "f1", tenantId = "t1", drawId = "d1", drawName = "Sorteo Mediodía",
                drawColorHex = 0xFF0F6B7A, cutoffTime = "12:00", payoutMultiplier = 80.0,
                raffleName = "Rifa 1", boothId = "b1", boothName = "Puesto 1",
                adminId = "a1", adminName = "A1", sellerId = "s1", sellerName = "S1",
                sellerRole = "SELLER", shiftDayKey = "2026-11-25", shiftDateMillis = 1000L,
                totalSold = 2400.0, playCount = 5
            )
        )
        // b2 avg = (6,000 + 12,000) / 2 = 9,000 -> tier >= 7,000 -> 50,000.0
        val recT2 = listOf(
            com.example.data.local.FinishedDrawRecordEntity(
                id = "f2", tenantId = "t2", drawId = "d2", drawName = "Sorteo Tarde",
                drawColorHex = 0xFFC9962B, cutoffTime = "15:00", payoutMultiplier = 80.0,
                raffleName = "Rifa 2", boothId = "b2", boothName = "Puesto 2",
                adminId = "a2", adminName = "A2", sellerId = "s2", sellerName = "S2",
                sellerRole = "SELLER", shiftDayKey = "2026-11-24", shiftDateMillis = 1000L,
                totalSold = 6000.0, playCount = 8
            ),
            com.example.data.local.FinishedDrawRecordEntity(
                id = "f3", tenantId = "t2", drawId = "d2", drawName = "Sorteo Tarde",
                drawColorHex = 0xFFC9962B, cutoffTime = "15:00", payoutMultiplier = 80.0,
                raffleName = "Rifa 2", boothId = "b2", boothName = "Puesto 2",
                adminId = "a2", adminName = "A2", sellerId = "s2", sellerName = "S2",
                sellerRole = "SELLER", shiftDayKey = "2026-11-25", shiftDateMillis = 2000L,
                totalSold = 12000.0, playCount = 12
            )
        )

        val drawsMap = mapOf("t1" to listOf(drawT1), "t2" to listOf(drawT2))
        val recordsMap = mapOf("t1" to recT1, "t2" to recT2)

        // Same-day check (forceOverrideTemporary = false): skips temporary b1, updates b2 to 50,000, ignores static b3
        val sameDayChanges = com.example.data.repository.DynamicBoothCapCalculator.evaluateDailyRolloverForAllBooths(
            booths = listOf(dynBoothTemp, dynBoothT2, staticBooth),
            drawsByTenant = drawsMap,
            finishedRecordsByTenant = recordsMap,
            forceOverrideTemporary = false
        )
        assertEquals(1, sameDayChanges.size)
        assertEquals("b2", sameDayChanges.first().second.id)
        assertEquals(50000.0, sameDayChanges.first().second.localSalesCapForDraw("d2"), 0.01)

        // New-day automatic rollover (forceOverrideTemporary = true): updates BOTH b1 (9,000 & clears temp) and b2 (50,000), ignores static b3
        val newDayChanges = com.example.data.repository.DynamicBoothCapCalculator.evaluateDailyRolloverForAllBooths(
            booths = listOf(dynBoothTemp, dynBoothT2, staticBooth),
            drawsByTenant = drawsMap,
            finishedRecordsByTenant = recordsMap,
            forceOverrideTemporary = true
        )
        assertEquals(2, newDayChanges.size)
        val b1Updated = newDayChanges.first { it.second.id == "b1" }.second
        val b2Updated = newDayChanges.first { it.second.id == "b2" }.second
        assertEquals(9000.0, b1Updated.localSalesCapForDraw("d1"), 0.01)
        assertFalse(b1Updated.isLimitTemporary)
        assertEquals(50000.0, b2Updated.localSalesCapForDraw("d2"), 0.01)
    }

    @Test
    fun posDrawsAreSortedByCutoffHourAscending() {
        val unsorted = listOf(
            com.example.data.local.DrawEntity(
                id = "d_night", tenantId = "t1", name = "Sorteo Noche", cutoffTime = "21:00", colorHex = 0xFF6B3FA0
            ),
            com.example.data.local.DrawEntity(
                id = "d_midday", tenantId = "t1", name = "Sorteo Mediodía", cutoffTime = "12:00", colorHex = 0xFF0F6B7A
            ),
            com.example.data.local.DrawEntity(
                id = "d_evening", tenantId = "t1", name = "Sorteo Tarde", cutoffTime = "3:00 PM", colorHex = 0xFFC9962B
            ),
            com.example.data.local.DrawEntity(
                id = "d_morning", tenantId = "t1", name = "Sorteo Mañana", cutoffTime = "9:00", colorHex = 0xFF1F7A52
            )
        )

        val sorted = com.example.data.repository.RestrictedNumberValidator.sortDrawsByCutoffAscending(unsorted)
        assertEquals(listOf("d_morning", "d_midday", "d_evening", "d_night"), sorted.map { it.id })
    }

    @Test
    fun qrReplicationPayloadExtractionAndRegimeOrderingWorkAccurately() {
        // 1. Extract PR1 code from direct payload, WhatsApp receipt text, or UUID folio
        assertEquals(
            "PR1-A1B2C3-9F8E7D",
            com.example.data.repository.TicketReplicationEvaluator.extractTicketCodeFromQrPayload(
                "  pr1-a1b2c3-9f8e7d  "
            )
        )
        assertEquals(
            "PR1-112233-ABCDEF",
            com.example.data.repository.TicketReplicationEvaluator.extractTicketCodeFromQrPayload(
                "Boleto Oficial\nFolio: 12345678\nCódigo QR: PR1-112233-ABCDEF\nTotal: C$ 50.00"
            )
        )
        assertEquals(
            "550e8400-e29b-41d4-a716-446655440000",
            com.example.data.repository.TicketReplicationEvaluator.extractTicketCodeFromQrPayload(
                "Folio: 550e8400-e29b-41d4-a716-446655440000"
            )
        )
        assertEquals(
            "CUSTOM123",
            com.example.data.repository.TicketReplicationEvaluator.extractTicketCodeFromQrPayload("QR: CUSTOM123")
        )

        // 2. Regime-aware item ordering: CONDITIONAL puts permitted first, restricted second; FREE_* preserves order
        val rules = mapOf("07" to restrictedRule("07"))
        val mixedItems = listOf(
            CartLineItem("07", 10.0),
            CartLineItem("22", 10.0),
            CartLineItem("35", 15.0)
        )
        val conditionalOrdered = com.example.data.repository.TicketReplicationEvaluator.orderItemsForBoothRegime(
            items = mixedItems,
            rulesMap = rules,
            regime = com.example.data.local.SalesRegime.CONDITIONAL
        )
        assertEquals(listOf("22", "35", "07"), conditionalOrdered.map { it.number })

        val freeCappedOrdered = com.example.data.repository.TicketReplicationEvaluator.orderItemsForBoothRegime(
            items = mixedItems,
            rulesMap = rules,
            regime = com.example.data.local.SalesRegime.FREE_CAPPED
        )
        assertEquals(listOf("07", "22", "35"), freeCappedOrdered.map { it.number })
    }

    @Test
    fun qrReplicationEvaluatesActiveTodayDrawsBoothConfigAndMultiDrawCharge() {
        val tz = java.util.TimeZone.getDefault()
        // Current server time: 2026-11-26 13:00:00
        val nowMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 13, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val tenantId = com.example.security.SecurityConstants.TENANT_INTERNAL

        val drawMorningExpired = com.example.data.local.DrawEntity(
            id = "d_11am", tenantId = tenantId, name = "Sorteo Mañana", cutoffTime = "11:00",
            payoutMultiplier = 80.0, maxTotalRiskCap = 20_000.0, colorHex = 0xFF0F6B7A
        )
        val drawAfternoonActive = com.example.data.local.DrawEntity(
            id = "d_3pm", tenantId = tenantId, name = "Sorteo Tarde", cutoffTime = "15:00",
            payoutMultiplier = 80.0, maxTotalRiskCap = 20_000.0, colorHex = 0xFFC9962B
        )
        val drawNightActive = com.example.data.local.DrawEntity(
            id = "d_9pm", tenantId = tenantId, name = "Sorteo Noche", cutoffTime = "21:00",
            payoutMultiplier = 80.0, maxTotalRiskCap = 20_000.0, colorHex = 0xFF6B3FA0
        )
        val drawUnpermitted = com.example.data.local.DrawEntity(
            id = "d_extra", tenantId = tenantId, name = "Sorteo Extra", cutoffTime = "18:00",
            payoutMultiplier = 80.0, maxTotalRiskCap = 20_000.0, colorHex = 0xFF1F7A52
        )

        val boothConditional = com.example.data.local.BoothEntity(
            id = "b_cond", tenantId = tenantId, adminId = "adm1", raffleName = "La Diaria",
            name = "Puesto Centro", location = "Centro", assignedSellerId = "s1",
            salesLimit = 50.0, baselineSalesLimit = 50.0,
            permittedDrawIdsCsv = "d_11am,d_3pm,d_9pm",
            drawSalesLimitsCsv = "d_3pm:4000.0,d_9pm:8000.0",
            salesRegime = com.example.data.local.SalesRegime.CONDITIONAL.name,
            capMode = com.example.data.local.CapMode.STATIC.name
        )

        // Source ticket has #07 (C$10) and #22 (C$15) = C$25 unit total
        // In d_3pm, #07 is restricted -> valid because #22 (C$15 >= C$10) is permitted and reordered first.
        // In d_9pm, #07 and #22 are both restricted -> INVALID (standalone restricted under CONDITIONAL).
        val rules = listOf(
            NumberRuleEntity(drawId = "d_3pm", tenantId = tenantId, number = "07", isRestricted = true),
            NumberRuleEntity(drawId = "d_9pm", tenantId = tenantId, number = "07", isRestricted = true),
            NumberRuleEntity(drawId = "d_9pm", tenantId = tenantId, number = "22", isRestricted = true)
        )
        val items = listOf(CartLineItem("07", 10.0), CartLineItem("22", 15.0))

        val candidates = com.example.data.repository.TicketReplicationEvaluator.buildActiveDrawCandidatesForToday(
            booth = boothConditional,
            tenantDraws = listOf(drawMorningExpired, drawAfternoonActive, drawNightActive, drawUnpermitted),
            items = items,
            allTenantNumberRules = rules,
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = nowMillis,
            timeZone = tz
        )

        // Only d_3pm and d_9pm are permitted AND active today at 13:00 (d_11am expired, d_extra unpermitted)
        assertEquals(listOf("d_3pm", "d_9pm"), candidates.map { it.draw.id })
        val cand3pm = candidates.first { it.draw.id == "d_3pm" }
        val cand9pm = candidates.first { it.draw.id == "d_9pm" }
        assertTrue(cand3pm.isEligible)
        assertEquals(listOf("22", "07"), cand3pm.normalizedItems.map { it.number })
        assertFalse(cand9pm.isEligible)

        // Under FREE_CAPPED (same booth limits, no P0 restricted bundling), BOTH d_3pm and d_9pm are eligible
        val boothFreeCapped = boothConditional.copy(
            salesRegime = com.example.data.local.SalesRegime.FREE_CAPPED.name
        )
        val freeCandidates = com.example.data.repository.TicketReplicationEvaluator.buildActiveDrawCandidatesForToday(
            booth = boothFreeCapped,
            tenantDraws = listOf(drawMorningExpired, drawAfternoonActive, drawNightActive, drawUnpermitted),
            items = items,
            allTenantNumberRules = rules,
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals(2, freeCandidates.size)
        assertTrue(freeCandidates.all { it.isEligible })

        // Verify booth per-number limit rejection (line amount C$60 > salesLimit C$50)
        val overLimitEval = com.example.data.repository.TicketReplicationEvaluator.evaluateCandidateDraw(
            draw = drawAfternoonActive,
            booth = boothFreeCapped,
            items = listOf(CartLineItem("22", 60.0)),
            rulesForDraw = emptyList(),
            existingActiveTicketsForDraw = emptyList(),
            todayRegistryEntry = null,
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertFalse(overLimitEval.isEligible)

        // Verify FREE_UNLIMITED allows > booth salesLimit but still enforces global draw maxTotalRiskCap
        val boothUnlimited = boothConditional.copy(
            salesRegime = com.example.data.local.SalesRegime.FREE_UNLIMITED.name
        )
        val unlimitedOk = com.example.data.repository.TicketReplicationEvaluator.evaluateCandidateDraw(
            draw = drawAfternoonActive,
            booth = boothUnlimited,
            items = listOf(CartLineItem("22", 100.0), CartLineItem("23", 40.0)), // 100 * 80 = 8000 <= 20000
            rulesForDraw = emptyList(),
            existingActiveTicketsForDraw = emptyList(),
            todayRegistryEntry = null,
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertTrue(unlimitedOk.isEligible)

        val unlimitedExceedsGlobal = com.example.data.repository.TicketReplicationEvaluator.evaluateCandidateDraw(
            draw = drawAfternoonActive,
            booth = boothUnlimited,
            items = listOf(CartLineItem("22", 300.0)), // 300 * 80 = 24000 > 20000
            rulesForDraw = emptyList(),
            existingActiveTicketsForDraw = emptyList(),
            todayRegistryEntry = null,
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertFalse(unlimitedExceedsGlobal.isEligible)

        // Verify multi-draw charge summary: C$25 unit ticket x 2 selected draws = C$50.00
        val scanned = com.example.data.repository.ScannedInternalTicket(
            folioUuid = "550e8400-e29b-41d4-a716-446655440000",
            qrCodeHash = "PR1-TEST01-ABC123",
            tenantId = tenantId,
            originalDrawId = "d_11am",
            originalDrawName = "Sorteo Mañana",
            originalBoothId = "b_other",
            originalBoothName = "Puesto Norte",
            originalSellerId = "s_other",
            originalSellerName = "María Interno",
            originalSellerRoleLabel = "Vendedor",
            originalCustomerName = "Venta Anónima",
            originalPaymentMethod = com.example.data.local.PaymentMethod.CASH,
            originalCreatedAt = nowMillis - 7_200_000L,
            items = items,
            unitTicketTotal = 25.0
        )
        val summary = com.example.data.repository.TicketReplicationEvaluator.buildChargeSummary(
            sourceTicket = scanned,
            selectedCandidates = freeCandidates,
            booth = boothFreeCapped,
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals(2, summary.totalDrawsCount)
        assertEquals(25.0, summary.unitTicketTotal, 0.001)
        assertEquals(50.0, summary.grandTotalToCharge, 0.001)
        assertEquals(2, summary.linesPerTicket)
    }

    @Test
    fun sellerTicketsSearchEngineFiltersByBoothDateDrawSortsDescAndIncludesRotatorAndDeletedReport() {
        val tz = java.util.TimeZone.getDefault()
        val baseCal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 27, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val t1000 = baseCal.timeInMillis
        val t1030 = t1000 + 30 * 60_000L
        val t1045 = t1000 + 45 * 60_000L
        val t1130ActiveNow = t1000 + 90 * 60_000L // 11:30 (before 15:00 cutoff -> ACTIVE)
        val t1600FinishedNow = t1000 + 360 * 60_000L // 16:00 (after 15:00 cutoff -> FINISHED)
        val yesterdayTs = t1000 - 86_400_000L

        val tenantId = com.example.security.SecurityConstants.TENANT_INTERNAL
        val seller = com.example.data.local.UserEntity(
            id = "u_seller", tenantId = tenantId, username = "v1", fullName = "Ana Vendedora",
            role = com.example.data.local.UserRole.SELLER.name, passwordHash = "h", passwordSalt = "s", twoFactorCode = "0000"
        )
        val rotator = com.example.data.local.UserEntity(
            id = "u_rotator", tenantId = tenantId, username = "r1", fullName = "Luis Rotador",
            role = com.example.data.local.UserRole.ROTATOR.name, passwordHash = "h", passwordSalt = "s", twoFactorCode = "0000"
        )
        val booth = com.example.data.local.BoothEntity(
            id = "booth_main", boothCode = "PST-0007", tenantId = tenantId, adminId = "adm1",
            raffleName = "La Diaria", name = "Puesto Central", location = "Centro",
            assignedSellerId = seller.id, salesLimit = 500.0, baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = "d_3pm,d_9pm"
        )
        val draw3pm = com.example.data.local.DrawEntity(
            id = "d_3pm", tenantId = tenantId, name = "Sorteo Tarde", cutoffTime = "15:00", colorHex = 0xFFC9962B
        )
        val draw9pm = com.example.data.local.DrawEntity(
            id = "d_9pm", tenantId = tenantId, name = "Sorteo Noche", cutoffTime = "21:00", colorHex = 0xFF6B3FA0
        )

        fun line(
            folio: String,
            boothId: String,
            boothCode: String,
            drawId: String,
            sellerId: String,
            number: String,
            amount: Double,
            createdAt: Long,
            voided: Boolean = false
        ) = TicketSaleEntity(
            ticketFolioUuid = folio,
            tenantId = tenantId,
            drawId = drawId,
            boothId = boothId,
            boothCode = boothCode,
            boothName = "Puesto Central",
            sellerId = sellerId,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = number,
            amount = amount,
            paymentMethod = "CASH",
            qrCodeHash = "PR1-${folio.take(6)}",
            physicalPrinted = false,
            isVoided = voided,
            createdAt = createdAt
        )

        val tickets = listOf(
            // Ticket 1 (10:00) by Seller: 2 numbers, total C$ 30
            line("folio111-aaaa", booth.id, "PST-0007", draw3pm.id, seller.id, "05", 10.0, t1000),
            line("folio111-aaaa", booth.id, "PST-0007", draw3pm.id, seller.id, "18", 20.0, t1000),
            // Ticket 2 (10:30) by Seller: DELETED, 1 number, C$ 50
            line("folio222-bbbb", booth.id, "PST-0007", draw3pm.id, seller.id, "44", 50.0, t1030, voided = true),
            // Ticket 3 (10:45) by Rotator on SAME booth: 3 numbers, total C$ 45
            line("folio333-cccc", booth.id, "PST-0007", draw3pm.id, rotator.id, "10", 15.0, t1045),
            line("folio333-cccc", booth.id, "PST-0007", draw3pm.id, rotator.id, "20", 15.0, t1045),
            line("folio333-cccc", booth.id, "PST-0007", draw3pm.id, rotator.id, "30", 15.0, t1045),
            // Noise: other booth, other draw, yesterday -> MUST BE EXCLUDED
            line("folio444-dddd", "other_booth", "PST-0099", draw3pm.id, seller.id, "99", 99.0, t1045),
            line("folio555-eeee", booth.id, "PST-0007", draw9pm.id, seller.id, "88", 88.0, t1045),
            line("folio666-ffff", booth.id, "PST-0007", draw3pm.id, seller.id, "77", 77.0, yesterdayTs)
        )

        val delReport = com.example.data.local.DeletedTicketReportEntity(
            tenantId = tenantId,
            ticketFolioUuid = "folio222-bbbb",
            shortTicketId = "FOLIO222",
            qrCodeHash = "PR1-folio2",
            boothId = booth.id,
            boothCode = "PST-0007",
            boothName = booth.name,
            drawId = draw3pm.id,
            drawName = draw3pm.name,
            drawDateKey = com.example.data.repository.SellerTicketsSearchEngine.dayKeyOf(t1030, tz),
            originalSellerId = seller.id,
            originalSellerName = seller.fullName,
            originalSellerRole = seller.role,
            deletedByUserId = seller.id,
            deletedByName = seller.fullName,
            deletedByRole = seller.role,
            numbersCount = 1,
            numbersSummary = "#44 (C$50.00)",
            totalAmount = 50.0,
            reason = "Error de digitación",
            originalSoldAt = t1030,
            deletedAt = t1030 + 60_000L
        )

        // Active draw check (11:30 < 15:00)
        val activeRes = com.example.data.repository.SellerTicketsSearchEngine.searchBoothTicketsByDateAndDraw(
            booth = booth,
            selectedDateMillis = t1000,
            drawId = draw3pm.id,
            draws = listOf(draw3pm, draw9pm),
            allTenantTickets = tickets,
            allUsers = listOf(seller, rotator),
            deletedReports = listOf(delReport),
            serverNowMillis = t1130ActiveNow,
            timeZone = tz
        )

        assertTrue(activeRes.hasResults)
        assertFalse(activeRes.isDrawFinished)
        assertEquals("PST-0007", activeRes.boothCode)
        assertEquals(2, activeRes.soldTicketsCount)
        assertEquals(1, activeRes.deletedTicketsCount)
        assertEquals(75.0, activeRes.totalSoldAmount, 0.01)
        assertEquals(50.0, activeRes.totalDeletedAmount, 0.01)

        // Contributors contain BOTH Seller and Rotator with correct role types
        assertEquals(2, activeRes.contributors.size)
        assertTrue(activeRes.contributors.any { it.fullName == "Ana Vendedora" && it.role == com.example.data.local.UserRole.SELLER })
        assertTrue(activeRes.contributors.any { it.fullName == "Luis Rotador" && it.role == com.example.data.local.UserRole.ROTATOR })

        // Ordered by sale time DESC (mayor a menor): 10:45 Rotator ticket FIRST, 10:00 Seller ticket SECOND
        assertEquals(listOf("folio333-cccc", "folio111-aaaa"), activeRes.soldTickets.map { it.folioUuid })
        assertEquals(3, activeRes.soldTickets[0].numbersCount)
        assertEquals(45.0, activeRes.soldTickets[0].totalPaid, 0.01)
        assertEquals(2, activeRes.soldTickets[1].numbersCount)
        assertEquals(30.0, activeRes.soldTickets[1].totalPaid, 0.01)
        assertTrue(activeRes.soldTickets.all { it.canDelete })

        // Deleted ticket carries its persisted deletion report
        assertEquals(1, activeRes.deletedTickets.size)
        assertEquals("Error de digitación", activeRes.deletedTickets.single().deletionReport?.reason)

        // After cutoff (16:00 > 15:00) -> draw is FINISHED and canDelete MUST be false
        val finishedRes = com.example.data.repository.SellerTicketsSearchEngine.searchBoothTicketsByDateAndDraw(
            booth = booth,
            selectedDateMillis = t1000,
            drawId = draw3pm.id,
            draws = listOf(draw3pm, draw9pm),
            allTenantTickets = tickets,
            allUsers = listOf(seller, rotator),
            deletedReports = listOf(delReport),
            serverNowMillis = t1600FinishedNow,
            timeZone = tz
        )
        assertTrue(finishedRes.isDrawFinished)
        assertTrue(finishedRes.soldTickets.none { it.canDelete })
    }

    @Test
    fun directMultiDrawAndFutureDateSalesCalculatesCombinedGrandTotalAndValidatesRules() {
        val tz = java.util.TimeZone.getTimeZone("America/Managua")
        val nowMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 4, 14, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val tomorrowMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 5, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextWeekMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 10, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayMillis = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 3, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val drawNoon = com.example.data.local.DrawEntity(
            id = "d_12", tenantId = "t1", name = "Sorteo Mediodía", cutoffTime = "12:00", colorHex = 0xFF0F6B7A
        )
        val drawNight = com.example.data.local.DrawEntity(
            id = "d_21", tenantId = "t1", name = "Sorteo Noche", cutoffTime = "21:00", colorHex = 0xFF6B3FA0
        )
        val booth = com.example.data.local.BoothEntity(
            id = "b1", tenantId = "t1", adminId = "a1", raffleId = "r1", raffleName = "Rifa Principal",
            name = "Puesto Central", location = "Centro", assignedSellerId = "s1",
            salesLimit = 500.0, baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = "d_12,d_21",
            drawSalesLimitsCsv = "d_12:50000.0,d_21:50000.0",
            capMode = com.example.data.local.CapMode.STATIC.name,
            salesRegime = com.example.data.local.SalesRegime.FREE_CAPPED.name
        )

        // 3 independent invoices: Today Night (C$ 45) + Tomorrow Noon (C$ 30) + Next Week Night (C$ 100) = C$ 175
        val requests = listOf(
            com.example.data.repository.MultiDrawDirectInvoiceRequest(
                draw = drawNight,
                targetDateKey = "2026-12-04",
                targetDateMillis = nowMillis,
                items = listOf(
                    com.example.data.repository.CartLineItem("15", 25.0),
                    com.example.data.repository.CartLineItem("28", 20.0)
                )
            ),
            com.example.data.repository.MultiDrawDirectInvoiceRequest(
                draw = drawNoon,
                targetDateKey = "2026-12-05",
                targetDateMillis = tomorrowMillis,
                items = listOf(com.example.data.repository.CartLineItem("07", 30.0))
            ),
            com.example.data.repository.MultiDrawDirectInvoiceRequest(
                draw = drawNight,
                targetDateKey = "2026-12-10",
                targetDateMillis = nextWeekMillis,
                items = listOf(
                    com.example.data.repository.CartLineItem("42", 60.0),
                    com.example.data.repository.CartLineItem("88", 40.0)
                )
            )
        )

        val summary = com.example.data.repository.TicketReplicationEvaluator.evaluateDirectMultiInvoices(
            requests = requests,
            booth = booth,
            allTenantNumberRules = emptyList(),
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = nowMillis,
            globalOperationsPaused = false,
            customer = null,
            timeZone = tz
        )

        assertTrue(summary.allValid)
        assertEquals(3, summary.totalInvoicesCount)
        assertEquals(3, summary.validInvoicesCount)
        assertEquals(0, summary.invalidInvoicesCount)
        assertEquals(5, summary.totalLinesCount)
        assertEquals(175.0, summary.grandTotalToCharge, 0.01)
        // Chronologically sorted: 2026-12-04 -> 2026-12-05 -> 2026-12-10
        assertEquals(listOf("2026-12-04", "2026-12-05", "2026-12-10"), summary.evaluatedInvoices.map { it.drawDateKey })

        // Past date and already-closed draw today must be rejected cleanly
        val invalidSummary = com.example.data.repository.TicketReplicationEvaluator.evaluateDirectMultiInvoices(
            requests = listOf(
                com.example.data.repository.MultiDrawDirectInvoiceRequest(
                    draw = drawNoon, // 12:00 already closed at 14:00 today
                    targetDateKey = "2026-12-04",
                    targetDateMillis = nowMillis,
                    items = listOf(com.example.data.repository.CartLineItem("10", 10.0))
                ),
                com.example.data.repository.MultiDrawDirectInvoiceRequest(
                    draw = drawNight,
                    targetDateKey = "2026-12-03",
                    targetDateMillis = yesterdayMillis,
                    items = listOf(com.example.data.repository.CartLineItem("11", 10.0))
                )
            ),
            booth = booth,
            allTenantNumberRules = emptyList(),
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = nowMillis,
            globalOperationsPaused = false,
            customer = null,
            timeZone = tz
        )
        assertFalse(invalidSummary.allValid)
        assertEquals(0, invalidSummary.validInvoicesCount)
        assertEquals(2, invalidSummary.invalidInvoicesCount)
    }

    @Test
    fun sellerFixedSalaryDistributes30_30_40AcrossThreeDraws() {
        val dist40 = com.example.ui.screens.distributeSellerFixedSalaryByDraw(40.0)
        assertEquals(12.0, dist40.shift1, 0.001)
        assertEquals(12.0, dist40.shift2, 0.001)
        assertEquals(16.0, dist40.shift3, 0.001)

        val dist500 = com.example.ui.screens.distributeSellerFixedSalaryByDraw(500.0)
        assertEquals(150.0, dist500.shift1, 0.001)
        assertEquals(150.0, dist500.shift2, 0.001)
        assertEquals(200.0, dist500.shift3, 0.001)

        // Exact sum preserved even on non-divisible decimal salaries
        val distOdd = com.example.ui.screens.distributeSellerFixedSalaryByDraw(333.33)
        assertEquals(100.0, distOdd.shift1, 0.001)
        assertEquals(100.0, distOdd.shift2, 0.001)
        assertEquals(133.33, distOdd.shift3, 0.001)
        assertEquals(333.33, distOdd.shift1 + distOdd.shift2 + distOdd.shift3, 0.001)

        val distZero = com.example.ui.screens.distributeSellerFixedSalaryByDraw(0.0)
        assertEquals(0.0, distZero.shift1, 0.001)
        assertEquals(0.0, distZero.shift2, 0.001)
        assertEquals(0.0, distZero.shift3, 0.001)
    }
}



