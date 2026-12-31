package com.example

import com.example.data.local.BoothEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import com.example.data.local.SalesRegime
import com.example.data.local.TicketSaleEntity
import com.example.data.repository.CartLineItem
import com.example.data.repository.RestrictedNumberValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PosEntryPreValidationTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun openServerMillis(): Long = Calendar.getInstance(tz).apply {
        set(2026, Calendar.NOVEMBER, 28, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sampleDraw(
        maxTotalRiskCap: Double = 7000.0, // C$ 100 max sale per number at 70x
        maxRestrictedPerBuyer: Double = 50.0,
        payoutMultiplier: Double = 70.0
    ) = DrawEntity(
        id = "d_11am",
        tenantId = "t1",
        name = "Sorteo 11 AM",
        colorHex = 0xFF0F766EL,
        cutoffTime = "11:00",
        payoutMultiplier = payoutMultiplier,
        maxTotalRiskCap = maxTotalRiskCap,
        maxRestrictedPerBuyer = maxRestrictedPerBuyer
    )

    private fun sampleBooth(
        regime: SalesRegime = SalesRegime.CONDITIONAL,
        salesLimit: Double = 200.0,
        localPrizeCap: Double = 14000.0 // C$ 200 max local sale at 70x
    ) = BoothEntity(
        id = "b1",
        tenantId = "t1",
        name = "Puesto Central",
        location = "Centro",
        adminId = "a1",
        assignedSellerId = "s1",
        salesRegime = regime.name,
        salesLimit = salesLimit,
        baselineSalesLimit = salesLimit,
        permittedDrawIdsCsv = "d_11am",
        drawSalesLimitsCsv = "d_11am:$localPrizeCap"
    )

    private fun shiftTicket(
        number: String,
        amount: Double,
        boothId: String = "b1",
        customerId: String? = null
    ) = TicketSaleEntity(
        ticketFolioUuid = "folio-existing",
        tenantId = "t1",
        drawId = "d_11am",
        boothId = boothId,
        boothCode = "P-01",
        boothName = "Puesto Central",
        sellerId = "s1",
        customerId = customerId,
        customerNameEnc = "",
        customerPhoneEnc = "",
        number = number,
        amount = amount,
        paymentMethod = com.example.data.local.PaymentMethod.CASH.name,
        qrCodeHash = "PR1-EXIST",
        physicalPrinted = true,
        createdAt = openServerMillis()
    )

    @Test
    fun blocksEntryWhenShiftMaxRiskCapWouldBeExceededAndReportsRemainingAvailable() {
        val draw = sampleDraw(maxTotalRiskCap = 7000.0) // max C$ 100 total on number "15"
        val booth = sampleBooth(regime = SalesRegime.FREE_CAPPED, salesLimit = 500.0, localPrizeCap = 70000.0)
        val existing = listOf(shiftTicket(number = "15", amount = 80.0, boothId = "other_booth"))

        // Adding C$ 30 on #15 -> 80 + 30 = 110 (7700 > 7000) -> REJECTED with available C$ 20.00
        val rejected = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("15", 30.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existing,
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(rejected.isValid)
        assertTrue(rejected.message.contains("tope máximo del turno"))
        assertTrue(rejected.message.contains("20.00"))

        // Adding C$ 20 on #15 -> 80 + 20 = 100 (7000 == 7000) -> ACCEPTED
        val accepted = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("15", 20.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existing,
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertTrue(accepted.isValid)
    }

    @Test
    fun freeUnlimitedBoothStillEnforcesSystemShiftMaxRiskCap() {
        val draw = sampleDraw(maxTotalRiskCap = 3500.0) // max C$ 50 at 70x
        val booth = sampleBooth(regime = SalesRegime.FREE_UNLIMITED, salesLimit = 10.0, localPrizeCap = 700.0)

        // C$ 40 passes despite booth salesLimit=10 because FREE_UNLIMITED ignores booth limits
        val ok = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("22", 40.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertTrue(ok.isValid)

        // C$ 60 exceeds system shift maxTotalRiskCap (4200 > 3500) -> BLOCKED
        val blocked = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("22", 60.0),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(blocked.isValid)
        assertTrue(blocked.message.contains("tope máximo del turno"))
    }

    @Test
    fun blocksBoothLocalPrizeCapAndSingleTicketLimitAndCustomCap() {
        val draw = sampleDraw(maxTotalRiskCap = 70000.0)
        val booth = sampleBooth(regime = SalesRegime.FREE_CAPPED, salesLimit = 50.0, localPrizeCap = 4200.0) // C$ 60 local
        val rulesMap = mapOf(
            "09" to NumberRuleEntity(tenantId = "t1", drawId = "d_11am", number = "09", customCap = 25.0)
        )

        // 1. Single-ticket per-number limit exceeded (C$ 55 > C$ 50)
        val ticketLimitRes = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("05", 55.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(ticketLimitRes.isValid)
        assertTrue(ticketLimitRes.message.contains("límite por número en un solo boleto"))

        // 2. Booth local draw prize cap exceeded (existing C$ 40 + C$ 30 = C$ 70 -> 4900 > 4200)
        val localCapRes = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("05", 30.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = listOf(shiftTicket("05", 40.0, boothId = "b1")),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(localCapRes.isValid)
        assertTrue(localCapRes.message.contains("tope máximo local del puesto"))

        // 3. Custom manual cap exceeded (C$ 30 > C$ 25)
        val customCapRes = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("09", 30.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(customCapRes.isValid)
        assertTrue(customCapRes.message.contains("tope manual"))
    }

    @Test
    fun enforcesRestrictedNumberDirectivesBeforeAddingToInvoice() {
        val draw = sampleDraw(maxTotalRiskCap = 70000.0, maxRestrictedPerBuyer = 30.0)
        val booth = sampleBooth(regime = SalesRegime.CONDITIONAL, salesLimit = 500.0, localPrizeCap = 70000.0)
        val rulesMap = mapOf(
            "07" to NumberRuleEntity(tenantId = "t1", drawId = "d_11am", number = "07", isRestricted = true),
            "11" to NumberRuleEntity(tenantId = "t1", drawId = "d_11am", number = "11", isRestricted = true)
        )

        // 1. Permitted-first rule: cannot add restricted #07 when cart has no permitted numbers yet
        val firstRestricted = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = emptyList(),
            candidate = CartLineItem("07", 10.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(firstRestricted.isValid)
        assertTrue(firstRestricted.message.contains("07"))

        // 2. With permitted #20 (C$ 10) already in cart: restricted #07 at C$ 10 is allowed, but C$ 20 fails Rule 2
        val permittedCart = listOf(CartLineItem("20", 10.0))
        val restrictedOk = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = permittedCart,
            candidate = CartLineItem("07", 10.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertTrue(restrictedOk.isValid)

        val restrictedOverAmt = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = permittedCart,
            candidate = CartLineItem("07", 20.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = emptyList(),
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(restrictedOverAmt.isValid)

        // 3. Per-buyer restricted limit exceeded for registered customer
        val customer = CustomerEntity(
            id = "c1",
            tenantId = "t1",
            sellerId = "s1",
            uniqueCode = "CLI-0001",
            nameEnc = "enc",
            phoneEnc = "enc",
            referralCode = "REF-1"
        )
        val buyerLimitRes = RestrictedNumberValidator.validateCandidateEntryForCart(
            currentCart = listOf(CartLineItem("20", 50.0), CartLineItem("21", 50.0)),
            candidate = CartLineItem("07", 20.0),
            draw = draw,
            booth = booth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = listOf(shiftTicket("11", 20.0, customerId = "c1")),
            selectedCustomer = customer,
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )
        assertFalse(buyerLimitRes.isValid)
        assertTrue(buyerLimitRes.message.contains("límite por comprador"))
    }

    @Test
    fun batchFilteringAddsOnlyValidNumbersAndReportsExactRejections() {
        val draw = sampleDraw(maxTotalRiskCap = 7000.0) // max C$ 100 per number
        val booth = sampleBooth(regime = SalesRegime.FREE_CAPPED, salesLimit = 200.0, localPrizeCap = 70000.0)
        val existing = listOf(shiftTicket("12", 95.0)) // only C$ 5 left on #12

        val batch = RestrictedNumberValidator.filterAndValidateEntriesForCart(
            currentCart = emptyList(),
            candidates = listOf(
                CartLineItem("11", 10.0),
                CartLineItem("12", 10.0), // exceeds shift cap -> must be rejected
                CartLineItem("13", 10.0)
            ),
            draw = draw,
            booth = booth,
            rulesMap = emptyMap(),
            existingDrawShiftTickets = existing,
            serverNowMillis = openServerMillis(),
            timeZone = tz
        )

        assertEquals(listOf("11", "13"), batch.addedItems.map { it.number })
        assertEquals(listOf("12"), batch.rejectedItems.map { it.number })
        assertEquals(2, batch.updatedCart.size)
        assertTrue(batch.hasRejections)
        assertTrue(batch.rejectionSummaryMessage.orEmpty().contains("12"))
    }
}
