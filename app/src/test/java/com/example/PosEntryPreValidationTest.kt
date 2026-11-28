package com.example

import com.example.data.local.*
import com.example.data.repository.CartLineItem
import com.example.data.repository.RestrictedNumberValidator
import com.example.security.SecurityConstants
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PosEntryPreValidationTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun openDrawTimestamp(): Long {
        return Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 28, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleDraw(
        maxTotalRiskCap: Double = 7_000.0, // max C$100 at 70x
        payoutMultiplier: Double = 70.0,
        maxRestrictedPerBuyer: Double = 30.0
    ) = DrawEntity(
        id = "draw_am",
        tenantId = SecurityConstants.TENANT_INTERNAL,
        name = "Mañana 11AM",
        colorHex = 0xFF006D77,
        cutoffTime = "11:00",
        payoutMultiplier = payoutMultiplier,
        maxTotalRiskCap = maxTotalRiskCap,
        maxRestrictedPerBuyer = maxRestrictedPerBuyer
    )

    private fun sampleBooth(
        regime: SalesRegime = SalesRegime.CONDITIONAL,
        salesLimit: Double = 50.0,
        localDrawPrizeCap: Double = 4_900.0 // max C$70 at 70x
    ) = BoothEntity(
        id = "booth_1",
        boothCode = "PST-001",
        tenantId = SecurityConstants.TENANT_INTERNAL,
        adminId = "admin_1",
        name = "Puesto Central",
        location = "Centro",
        assignedSellerId = "seller_1",
        salesRegime = regime.name,
        salesLimit = salesLimit,
        baselineSalesLimit = salesLimit,
        permittedDrawIdsCsv = "draw_am",
        drawSalesLimitsCsv = "draw_am:$localDrawPrizeCap"
    )

    private fun existingSale(
        number: String,
        amount: Double,
        boothId: String = "booth_1",
        customerId: String? = null
    ) = TicketSaleEntity(
        id = "sale_${number}_${amount}_${boothId}",
        ticketFolioUuid = "folio_existing",
        tenantId = SecurityConstants.TENANT_INTERNAL,
        drawId = "draw_am",
        boothId = boothId,
        sellerId = "seller_1",
        customerId = customerId,
        customerNameEnc = "",
        customerPhoneEnc = "",
        number = number,
        amount = amount,
        paymentMethod = PaymentMethod.CASH.name,
        qrCodeHash = "PR1-EXIST",
        createdAt = openDrawTimestamp() - 60_000L
    )

    @Test
    fun rejectsEntryExceedingMaxShiftRiskCapBeforeAddingToCart() {
        val now = openDrawTimestamp()
        val draw = sampleDraw(maxTotalRiskCap = 7_000.0, payoutMultiplier = 70.0) // max C$100 across shift
        val booth = sampleBooth(salesLimit = 200.0, localDrawPrizeCap = 20_000.0)
        // Another booth already sold C$85 on #14 -> only C$15 left in shift cap
        val existingTickets = listOf(existingSale(number = "14", amount = 85.0, boothId = "booth_other"))

        val rejected = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("14", 20.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existingTickets,
            serverNowMillis = now,
            timeZone = tz
        )
        assertFalse("Must reject #14 when shift cap is exceeded", rejected.isValid)
        assertTrue(rejected.message.contains("tope máximo del turno"))
        assertTrue(rejected.message.contains("15.00"))

        val accepted = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("14", 15.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existingTickets,
            serverNowMillis = now,
            timeZone = tz
        )
        assertTrue("Exact remaining C$15 must be allowed", accepted.isValid)
    }

    @Test
    fun rejectsEntryExceedingBoothLocalShiftCapAndSingleTicketLimit() {
        val now = openDrawTimestamp()
        val draw = sampleDraw(maxTotalRiskCap = 70_000.0, payoutMultiplier = 70.0)
        val booth = sampleBooth(salesLimit = 50.0, localDrawPrizeCap = 4_900.0) // max C$70 local at 70x
        val existingTickets = listOf(existingSale(number = "22", amount = 45.0, boothId = "booth_1"))

        // Single-ticket limit check (> C$50 on a single ticket)
        val overTicket = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = listOf(CartLineItem("05", 30.0)),
            candidate = CartLineItem("05", 25.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existingTickets,
            serverNowMillis = now,
            timeZone = tz
        )
        assertFalse(overTicket.isValid)
        assertTrue(overTicket.message.contains("un solo boleto"))

        // Local booth prize cap check (45 + 30 = 75 > 70 max local)
        val overLocal = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("22", 30.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existingTickets,
            serverNowMillis = now,
            timeZone = tz
        )
        assertFalse(overLocal.isValid)
        assertTrue(overLocal.message.contains("tope máximo local"))
        assertTrue(overLocal.message.contains("25.00"))
    }

    @Test
    fun enforcesRestrictedNumberDirectivesBeforeAddingToCart() {
        val now = openDrawTimestamp()
        val draw = sampleDraw(maxTotalRiskCap = 70_000.0, payoutMultiplier = 70.0)
        val booth = sampleBooth(regime = SalesRegime.CONDITIONAL, salesLimit = 100.0, localDrawPrizeCap = 70_000.0)
        val rulesMap = mapOf(
            "25" to NumberRuleEntity(
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = draw.id,
                number = "25",
                isRestricted = true
            )
        )

        // 1. Standalone restricted blocked immediately (Permitted-First)
        val standalone = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("25", 10.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = now,
            timeZone = tz
        )
        assertFalse(standalone.isValid)
        assertTrue(standalone.message.contains("RESTRINGIDO"))

        // 2. Restricted > C$10 with only 1 permitted number violates Rule (1) -> blocked before adding!
        val violatesRule1 = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = listOf(CartLineItem("07", 20.0)),
            candidate = CartLineItem("25", 20.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = now,
            timeZone = tz
        )
        assertFalse("Must block restricted >10 without 2 qualifying permitted numbers", violatesRule1.isValid)
        assertTrue(violatesRule1.message.contains("Regla (1)"))

        // 3. Once 2 qualifying permitted numbers (>= 20) are in the cart, restricted #25 (C$20) IS accepted!
        val meetsRule1 = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = listOf(CartLineItem("07", 20.0), CartLineItem("08", 25.0)),
            candidate = CartLineItem("25", 20.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = now,
            timeZone = tz
        )
        assertTrue("Must accept restricted #25 once Rule (1) is satisfied", meetsRule1.isValid)
    }

    @Test
    fun batchFilterAddsOnlyValidNumbersAndReportsRejectedReasons() {
        val now = openDrawTimestamp()
        val draw = sampleDraw(maxTotalRiskCap = 7_000.0, payoutMultiplier = 70.0) // max C$100 per number
        val booth = sampleBooth(regime = SalesRegime.CONDITIONAL, salesLimit = 100.0, localDrawPrizeCap = 70_000.0)
        val rulesMap = mapOf(
            "33" to NumberRuleEntity(
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = draw.id,
                number = "33",
                isRestricted = true
            )
        )
        // #14 is already at C$95 sold in the shift (only C$5 left)
        val existingTickets = listOf(existingSale("14", 95.0, boothId = "booth_other"))

        val batch = RestrictedNumberValidator.filterAndValidateEntriesForCart(
            currentCart = emptyList(),
            candidates = listOf(
                CartLineItem("05", 10.0), // valid permitted
                CartLineItem("14", 10.0), // exceeds shift max cap -> REJECTED
                CartLineItem("33", 20.0)  // restricted > 10 with only 1 permitted -> REJECTED
            ),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = existingTickets,
            serverNowMillis = now,
            timeZone = tz
        )

        assertEquals(1, batch.addedItems.size)
        assertEquals("05", batch.addedItems.single().number)
        assertEquals(1, batch.updatedCart.size)
        assertEquals(2, batch.rejectedItems.size)
        assertEquals(setOf("14", "33"), batch.rejectedItems.map { it.number }.toSet())
        assertTrue(batch.rejectionSummaryMessage.orEmpty().contains("14"))
        assertTrue(batch.rejectionSummaryMessage.orEmpty().contains("33"))
    }
}
