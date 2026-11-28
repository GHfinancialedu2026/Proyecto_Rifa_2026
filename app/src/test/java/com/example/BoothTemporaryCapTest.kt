package com.example

import com.example.data.local.BoothEntity
import com.example.data.local.CapMode
import com.example.data.local.DrawEntity
import com.example.data.repository.DynamicBoothCapCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoothTemporaryCapTest {

    private fun draw(id: String, name: String, mult: Double = 80.0): DrawEntity = DrawEntity(
        id = id,
        tenantId = "internal",
        name = name,
        colorHex = 0xFF0F6B7A,
        cutoffTime = "11:00",
        payoutMultiplier = mult,
        maxTotalRiskCap = 50000.0
    )

    private fun sampleBooth(): BoothEntity = BoothEntity(
        id = "b1",
        tenantId = "internal",
        adminId = "admin1",
        name = "Puesto Central",
        location = "Centro",
        assignedSellerId = "seller1",
        salesLimit = 80.0,
        baselineSalesLimit = 80.0,
        capMode = CapMode.DYNAMIC.name,
        permittedDrawIdsCsv = "d1,d2",
        drawSalesLimitsCsv = BoothEntity.encodeDrawSalesLimitsCsv(
            mapOf("d1" to 5000.0, "d2" to 6000.0)
        ),
        isLimitTemporary = false
    )

    @Test
    fun addingTemporaryAmountToSingleDrawAutoUpdatesCapAndSalesLimitPreservingBaseline() {
        val d1 = draw("d1", "Mediodía", mult = 80.0)
        val booth = sampleBooth()

        // Current cap 5,000 + 3,000 = 8,000 -> at 80x equiv max sale/num = 100.0 (> current salesLimit 80.0)
        val result = DynamicBoothCapCalculator.applyManualOrTemporaryCapAdjustment(
            booth = booth,
            targetDraws = listOf(d1),
            addedAmount = 3000.0,
            isTemporary = true
        )

        assertEquals(8000.0, result.updatedBooth.localSalesCapForDraw("d1"), 0.01)
        assertEquals(6000.0, result.updatedBooth.localSalesCapForDraw("d2"), 0.01)
        assertEquals(100.0, result.updatedBooth.salesLimit, 0.01)
        assertEquals(80.0, result.updatedBooth.baselineSalesLimit, 0.01)
        assertTrue(result.updatedBooth.isLimitTemporary)
    }

    @Test
    fun addingTemporaryAmountToAllDrawsUpdatesEveryDrawAutomatically() {
        val d1 = draw("d1", "Mediodía", mult = 80.0)
        val d2 = draw("d2", "Noche", mult = 80.0)
        val booth = sampleBooth()

        val result = DynamicBoothCapCalculator.applyManualOrTemporaryCapAdjustment(
            booth = booth,
            targetDraws = listOf(d1, d2),
            addedAmount = 2000.0,
            isTemporary = true
        )

        assertEquals(7000.0, result.updatedBooth.localSalesCapForDraw("d1"), 0.01)
        assertEquals(8000.0, result.updatedBooth.localSalesCapForDraw("d2"), 0.01)
        assertEquals(100.0, result.updatedBooth.salesLimit, 0.01)
        assertEquals(80.0, result.updatedBooth.baselineSalesLimit, 0.01)
        assertTrue(result.updatedBooth.isLimitTemporary)
    }

    @Test
    fun dailyRolloverClearsTemporaryCapAndRestoresBaselineSalesLimit() {
        val d1 = draw("d1", "Mediodía", mult = 80.0)
        val d2 = draw("d2", "Noche", mult = 80.0)
        val booth = sampleBooth()

        val tempResult = DynamicBoothCapCalculator.applyManualOrTemporaryCapAdjustment(
            booth = booth,
            targetDraws = listOf(d1),
            addedAmount = 5000.0,
            isTemporary = true
        )
        assertEquals(10000.0, tempResult.updatedBooth.localSalesCapForDraw("d1"), 0.01)
        assertEquals(125.0, tempResult.updatedBooth.salesLimit, 0.01)
        assertTrue(tempResult.updatedBooth.isLimitTemporary)

        // Daily rollover with clearTemporaryFlag = true restores dynamic cap (5,000 min) & baselineSalesLimit (80.0)
        val rolledOver = DynamicBoothCapCalculator.applyDynamicCapsIfChanged(
            booth = tempResult.updatedBooth,
            tenantDraws = listOf(d1, d2),
            finishedRecords = emptyList(),
            clearTemporaryFlag = true
        )
        assertNotNull(rolledOver)
        assertEquals(5000.0, rolledOver!!.localSalesCapForDraw("d1"), 0.01)
        assertEquals(80.0, rolledOver.salesLimit, 0.01)
        assertFalse(rolledOver.isLimitTemporary)
    }

    @Test
    fun permanentDirectCapUpdatesBaselineSalesLimit() {
        val d1 = draw("d1", "Mediodía", mult = 80.0)
        val booth = sampleBooth()

        val result = DynamicBoothCapCalculator.applyManualOrTemporaryCapAdjustment(
            booth = booth,
            targetDraws = listOf(d1),
            directTargetCap = 12000.0,
            isTemporary = false
        )

        assertEquals(12000.0, result.updatedBooth.localSalesCapForDraw("d1"), 0.01)
        assertEquals(150.0, result.updatedBooth.salesLimit, 0.01)
        assertEquals(150.0, result.updatedBooth.baselineSalesLimit, 0.01)
        assertFalse(result.updatedBooth.isLimitTemporary)
    }
}
