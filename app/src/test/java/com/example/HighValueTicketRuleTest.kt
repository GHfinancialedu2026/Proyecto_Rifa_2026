package com.example

import com.example.data.local.BoothEntity
import com.example.data.local.DrawEntity
import com.example.data.local.SalesRegime
import com.example.data.repository.CartLineItem
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.TicketReplicationEvaluator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HighValueTicketRuleTest {

    @Test
    fun singleNumber_atOrBelow40_isAllowed() {
        assertTrue(
            RestrictedNumberValidator.validateHighValueCompanionRule(
                listOf(CartLineItem("15", 40.0))
            ).isValid
        )
        assertTrue(
            RestrictedNumberValidator.validateHighValueCompanionRule(
                listOf(CartLineItem("15", 35.0))
            ).isValid
        )
        assertTrue(
            RestrictedNumberValidator.validateHighValueCompanionRule(
                listOf(CartLineItem("07", 10.0))
            ).isValid
        )
    }

    @Test
    fun multipleNumbers_allAtOrBelow40_areAllowed() {
        assertTrue(
            RestrictedNumberValidator.validateHighValueCompanionRule(
                listOf(
                    CartLineItem("05", 10.0),
                    CartLineItem("12", 25.0),
                    CartLineItem("33", 40.0),
                    CartLineItem("88", 39.0)
                )
            ).isValid
        )
    }

    @Test
    fun singleNumber_above40_isBlocked() {
        val result41 = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(CartLineItem("25", 41.0))
        )
        assertFalse(result41.isValid)
        assertTrue(result41.message.contains("40"))

        val result100 = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(CartLineItem("09", 100.0))
        )
        assertFalse(result100.isValid)
    }

    @Test
    fun sameNumberSplitAcrossTwoLines_above40Total_isBlocked() {
        // Two lines on the SAME number (#05: 25 + 25 = 50) count as 1 distinct number > 40 -> blocked
        val result = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(
                CartLineItem("5", 25.0),
                CartLineItem("05", 25.0)
            )
        )
        assertFalse(result.isValid)
    }

    @Test
    fun numberAbove40_withOnlyNumbersBelow40_isBlocked() {
        val result = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(
                CartLineItem("10", 50.0),
                CartLineItem("20", 35.0),
                CartLineItem("30", 20.0),
                CartLineItem("40", 39.0)
            )
        )
        assertFalse(result.isValid)
    }

    @Test
    fun numberAbove40_withAnotherDistinctNumberOf40_isAllowed() {
        val result = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(
                CartLineItem("10", 50.0),
                CartLineItem("20", 40.0)
            )
        )
        assertTrue(result.isValid)
    }

    @Test
    fun twoOrMoreNumbersAbove40_areAllowed() {
        val result = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(
                CartLineItem("10", 50.0),
                CartLineItem("20", 45.0)
            )
        )
        assertTrue(result.isValid)
    }

    @Test
    fun numberAbove40_withCompanion40AndSmallerNumbers_isAllowed() {
        val result = RestrictedNumberValidator.validateHighValueCompanionRule(
            listOf(
                CartLineItem("10", 60.0),
                CartLineItem("20", 15.0),
                CartLineItem("30", 25.0),
                CartLineItem("40", 40.0)
            )
        )
        assertTrue(result.isValid)
    }

    @Test
    fun ticketReplicationEvaluator_enforcesHighValueCompanionRule() {
        val tz = TimeZone.getTimeZone("UTC")
        val nowMillis = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 16, 10, 0, 0)
        }.timeInMillis

        val draw = DrawEntity(
            id = "d_tarde",
            tenantId = "TENANT_INTERNAL",
            name = "Tarde",
            cutoffTime = "15:00",
            colorHex = 0xFF0F766EL,
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 50_000.0
        )
        val booth = BoothEntity(
            id = "b_1",
            tenantId = "TENANT_INTERNAL",
            adminId = "admin_1",
            raffleId = "r_1",
            name = "Puesto Central",
            location = "Centro",
            assignedSellerId = "s_1",
            salesLimit = 200.0,
            baselineSalesLimit = 200.0,
            permittedDrawIdsCsv = draw.id,
            drawSalesLimitsCsv = "${draw.id}:20000",
            salesRegime = SalesRegime.CONDITIONAL.name
        )

        val blockedSingle = TicketReplicationEvaluator.evaluateCandidateDraw(
            draw = draw,
            booth = booth,
            items = listOf(CartLineItem("22", 50.0)),
            rulesForDraw = emptyList(),
            existingActiveTicketsForDraw = emptyList(),
            todayRegistryEntry = null,
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertFalse(blockedSingle.isEligible)

        val allowedWithCompanion40 = TicketReplicationEvaluator.evaluateCandidateDraw(
            draw = draw,
            booth = booth,
            items = listOf(
                CartLineItem("22", 50.0),
                CartLineItem("33", 40.0)
            ),
            rulesForDraw = emptyList(),
            existingActiveTicketsForDraw = emptyList(),
            todayRegistryEntry = null,
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertTrue(allowedWithCompanion40.isEligible)
    }
}
