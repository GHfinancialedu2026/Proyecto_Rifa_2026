package com.example

import com.example.data.local.BoothPaperRollConfigEntity
import com.example.data.local.PaperRollConsumptionLogEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.SystemPreferences
import com.example.data.local.ThermalPrinterConfig
import com.example.data.local.ThermalRollSize
import com.example.data.repository.CartLineItem
import com.example.data.repository.PaperRollConsumptionEngine
import com.example.data.repository.PaperRollStockLevel
import com.example.data.repository.TicketReceiptResult
import org.junit.Assert.*
import org.junit.Test

class PaperRollConsumptionEngineTest {

    private fun sampleReceipt(itemCount: Int, reprintCount: Int = 0): TicketReceiptResult {
        val items = (1..itemCount).map { idx ->
            CartLineItem(
                number = idx.toString().padStart(2, '0'),
                amount = 10.0
            )
        }
        return TicketReceiptResult(
            folioUuid = "PR1-TEST001",
            ticketIds = (1..itemCount).map { idx -> "NUM-1000-$idx" },
            raffleName = "Lotería Central",
            drawName = "12:00 PM",
            boothName = "Puesto 01",
            sellerName = "Vendedor Uno",
            items = items,
            totalAmount = items.sumOf { it.amount },
            paymentMethod = PaymentMethod.CASH,
            qrVerificationCode = "PR1-VERIFY001",
            physicalPrinted = true,
            appliedPromotions = emptyList(),
            reprintCount = reprintCount,
            timestamp = 1_700_000_000_000L
        )
    }

    @Test
    fun measureTicketLengthCm_scalesWithItemsQrAndCopies() {
        val prefs = SystemPreferences(
            printerConfig = ThermalPrinterConfig(
                paperRollSize = ThermalRollSize.MM_58,
                copiesCount = 1
            )
        )
        val original1 = PaperRollConsumptionEngine.measureTicketLengthCm(
            receipt = sampleReceipt(itemCount = 1, reprintCount = 0),
            prefs = prefs,
            isOriginal = true
        )
        val original5 = PaperRollConsumptionEngine.measureTicketLengthCm(
            receipt = sampleReceipt(itemCount = 5, reprintCount = 0),
            prefs = prefs,
            isOriginal = true
        )
        val reprint1 = PaperRollConsumptionEngine.measureTicketLengthCm(
            receipt = sampleReceipt(itemCount = 1, reprintCount = 1),
            prefs = prefs,
            isOriginal = false
        )
        val twoCopiesPrefs = prefs.copy(
            printerConfig = prefs.printerConfig.copy(copiesCount = 2)
        )
        val original1TwoCopies = PaperRollConsumptionEngine.measureTicketLengthCm(
            receipt = sampleReceipt(itemCount = 1, reprintCount = 0),
            prefs = twoCopiesPrefs,
            isOriginal = true
        )

        assertTrue("More numbers must consume more paper ($original5 > $original1)", original5 > original1)
        assertTrue(
            "Original with locked 2.5x2.5 cm QR and unique IDs must be longer than reprint ($original1 > $reprint1)",
            original1 > reprint1
        )
        assertEquals(
            "Two copies must double single copy consumption",
            original1 * 2.0,
            original1TwoCopies,
            0.25
        )
    }

    @Test
    fun measureReportLengthCm_increasesWithMoreLinesAndNarrowerRoll() {
        val prefs58 = SystemPreferences(
            printerConfig = ThermalPrinterConfig(paperRollSize = ThermalRollSize.MM_58)
        )
        val prefs80 = SystemPreferences(
            printerConfig = ThermalPrinterConfig(paperRollSize = ThermalRollSize.MM_80)
        )
        val longLines = List(12) { idx ->
            "Registro detallado de venta #$idx con descripción extensa para forzar ajuste de línea"
        }
        val shortReport = PaperRollConsumptionEngine.measureReportLengthCm(
            title = "Resumen",
            subtitle = "Puesto 01",
            lines = listOf("Total: $100"),
            footer = "Fin",
            prefs = prefs58
        )
        val longReport58 = PaperRollConsumptionEngine.measureReportLengthCm(
            title = "Resumen Completo",
            subtitle = "Puesto 01",
            lines = longLines,
            footer = "Fin de reporte",
            prefs = prefs58
        )
        val longReport80 = PaperRollConsumptionEngine.measureReportLengthCm(
            title = "Resumen Completo",
            subtitle = "Puesto 01",
            lines = longLines,
            footer = "Fin de reporte",
            prefs = prefs80
        )

        assertTrue("Long report must use more cm than short report", longReport58 > shortReport)
        assertTrue("Narrower 58mm roll wraps more lines than 80mm roll", longReport58 > longReport80)
    }

    @Test
    fun computeBoothPaperStatus_transitionsFromOptimalToEmergencyDepletedAndRestock() {
        val boothId = "booth-1"
        val logs = listOf(
            PaperRollConsumptionLogEntity(
                id = "log-1",
                tenantId = "t1",
                adminId = "admin-1",
                boothId = boothId,
                boothName = "Puesto 01",
                sellerId = "s1",
                sellerName = "Ana",
                documentType = PaperRollConsumptionLogEntity.DOC_ORIGINAL_TICKET,
                referenceId = "PR1-001",
                description = "Boleto Original PR1-001",
                printedCm = 12.0,
                remainingCmAfter = 14988.0,
                remainingRollsAfter = 4.996,
                triggeredEmergencyAlert = false
            ),
            PaperRollConsumptionLogEntity(
                id = "log-2",
                tenantId = "t1",
                adminId = "admin-1",
                boothId = boothId,
                boothName = "Puesto 01",
                sellerId = "s1",
                sellerName = "Ana",
                documentType = PaperRollConsumptionLogEntity.DOC_REPORT,
                referenceId = "REP-001",
                description = "Cierre Diario",
                printedCm = 18.0,
                remainingCmAfter = 14970.0,
                remainingRollsAfter = 4.99,
                triggeredEmergencyAlert = false
            )
        )

        // 1. Unconfigured booth
        val unconfigured = PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = boothId,
            boothName = "Puesto 01",
            config = null,
            logs = logs
        )
        assertFalse(unconfigured.isConfigured)
        assertEquals(PaperRollStockLevel.UNCONFIGURED, unconfigured.level)
        assertEquals(1, unconfigured.printedTicketsCount)
        assertEquals(1, unconfigured.printedReportsCount)

        // 2. Optimal stock: 5 rolls x 3000 cm = 15000 cm, min = 1 roll, consumed = 300 cm -> 4.9 rolls left
        val optimalCfg = BoothPaperRollConfigEntity(
            boothId = boothId,
            tenantId = "t1",
            adminId = "admin-1",
            boothName = "Puesto 01",
            rollWidthCm = 5.8,
            rollLengthCm = 3000.0,
            assignedRollsCount = 5,
            minRollsThreshold = 1.0,
            totalAssignedCm = 15000.0,
            totalConsumedCm = 300.0
        )
        val optimal = PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = boothId,
            boothName = "Puesto 01",
            config = optimalCfg,
            logs = logs
        )
        assertTrue(optimal.isConfigured)
        assertEquals(PaperRollStockLevel.OPTIMAL, optimal.level)
        assertFalse(optimal.isAtOrBelowMinimum)
        assertEquals(4.9, optimal.remainingRolls, 0.01)
        assertEquals(14700.0, optimal.remainingCm, 0.1)

        // 3. Warning low: 1.3 rolls left (<= 1.5 * minThreshold of 1.0, > 1.0)
        val warningCfg = optimalCfg.copy(totalConsumedCm = 11100.0)
        val warning = PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = boothId,
            boothName = "Puesto 01",
            config = warningCfg,
            logs = logs
        )
        assertEquals(PaperRollStockLevel.WARNING_LOW, warning.level)
        assertFalse(warning.isAtOrBelowMinimum)

        // 4. Emergency minimum reached: exactly 1.0 roll left (<= minRollsThreshold)
        val emergencyCfg = optimalCfg.copy(totalConsumedCm = 12000.0)
        val emergency = PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = boothId,
            boothName = "Puesto 01",
            config = emergencyCfg,
            logs = logs
        )
        assertEquals(PaperRollStockLevel.EMERGENCY_MINIMUM, emergency.level)
        assertTrue(emergency.isAtOrBelowMinimum)
        assertFalse(emergency.isDepleted)
        assertEquals(1.0, emergency.remainingRolls, 0.01)

        // 5. Depleted: consumed >= assigned
        val depletedCfg = optimalCfg.copy(totalConsumedCm = 15000.0)
        val depleted = PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = boothId,
            boothName = "Puesto 01",
            config = depletedCfg,
            logs = logs
        )
        assertEquals(PaperRollStockLevel.DEPLETED, depleted.level)
        assertTrue(depleted.isAtOrBelowMinimum)
        assertTrue(depleted.isDepleted)
        assertEquals(0.0, depleted.remainingCm, 0.01)

        // 6. After restocking +3 rolls (+9000 cm) -> back to OPTIMAL with 3.0 rolls remaining
        val restockedCfg = depletedCfg.copy(
            assignedRollsCount = depletedCfg.assignedRollsCount + 3,
            totalAssignedCm = depletedCfg.totalAssignedCm + 9000.0
        )
        val restocked = PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = boothId,
            boothName = "Puesto 01",
            config = restockedCfg,
            logs = logs
        )
        assertEquals(PaperRollStockLevel.OPTIMAL, restocked.level)
        assertFalse(restocked.isAtOrBelowMinimum)
        assertFalse(restocked.isDepleted)
        assertEquals(3.0, restocked.remainingRolls, 0.01)
    }
}
