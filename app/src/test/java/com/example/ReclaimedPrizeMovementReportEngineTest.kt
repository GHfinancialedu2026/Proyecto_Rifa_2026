package com.example

import com.example.data.local.ReclaimedPendingPrizeEntity
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.local.ReclaimedPrizeReturnInvoiceEntity
import com.example.data.local.ReclaimedPrizeReturnInvoiceStatus
import com.example.data.repository.ReclaimedMovementReportFilter
import com.example.data.repository.ReclaimedPrizeMovementReportEngine
import com.example.data.repository.ReclaimedPrizeMovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ReclaimedPrizeMovementReportEngineTest {

    private fun samplePrize(
        id: String,
        folio: String,
        shortFolio: String,
        amount: Double,
        status: ReclaimedPrizeCustodyStatus,
        createdAt: Long
    ) = ReclaimedPendingPrizeEntity(
        id = id,
        tenantId = "t1",
        ticketFolioUuid = "uuid-$id",
        shortFolio = shortFolio,
        drawId = "d1",
        drawName = "Diaria 11AM",
        drawDateKey = "2026-12-15",
        drawDateDisplay = "15/12/2026",
        winningNumber = "42",
        boothId = "b1",
        boothCode = "P-01",
        boothName = "Puesto Central",
        sellerId = "s1",
        sellerName = "Ana Vendedora",
        adminId = "a1",
        adminName = "Carlos Admin",
        sourceInvoiceId = "inv-$id",
        sourceInvoiceFolio = folio,
        prizeAmount = amount,
        status = status.name,
        createdAt = createdAt,
        updatedAt = createdAt
    )

    private fun sampleReturnInvoice(
        id: String,
        returnFolio: String,
        reclaimedPrizeId: String,
        sourceFolio: String,
        shortFolio: String,
        amount: Double,
        status: ReclaimedPrizeReturnInvoiceStatus,
        createdAt: Long
    ) = ReclaimedPrizeReturnInvoiceEntity(
        id = id,
        returnInvoiceFolio = returnFolio,
        tenantId = "t1",
        reclaimedPrizeId = reclaimedPrizeId,
        sourceCollectionInvoiceId = "inv-$reclaimedPrizeId",
        sourceCollectionInvoiceFolio = sourceFolio,
        ticketFolioUuid = "uuid-$reclaimedPrizeId",
        shortFolio = shortFolio,
        winningNumber = "42",
        drawId = "d1",
        drawName = "Diaria 11AM",
        drawDateKey = "2026-12-15",
        drawDateDisplay = "15/12/2026",
        boothId = "b1",
        boothCode = "P-01",
        boothName = "Puesto Central",
        sellerId = "s1",
        sellerName = "Ana Vendedora",
        adminId = "a1",
        adminName = "Carlos Admin",
        prizeAmount = amount,
        status = status.name,
        reasonNote = "Cliente acudió a cobrar premio",
        createdAt = createdAt,
        updatedAt = createdAt
    )

    @Test
    fun custodyStatus_allowsAdminReturnOnlyWhileNotInCajaOrAuthorizedBack() {
        assertTrue(ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN.canAdminIssueReturnInvoice)
        assertTrue(ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC.canAdminIssueReturnInvoice)
        assertFalse(ReclaimedPrizeCustodyStatus.HELD_BY_CAJA.canAdminIssueReturnInvoice)
        assertFalse(ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA.canAdminIssueReturnInvoice)
        assertFalse(ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM.canAdminIssueReturnInvoice)
        assertFalse(ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER.canAdminIssueReturnInvoice)
        assertFalse(ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT.canAdminIssueReturnInvoice)
        assertFalse(ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT.canAdminIssueReturnInvoice)
    }

    @Test
    fun movementReport_computesSummaryFiltersAndPrintableOutputAccurately() {
        val prizes = listOf(
            samplePrize("p1", "FAC-001", "BOL-101", 700.0, ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN, 1_000L),
            samplePrize("p2", "FAC-002", "BOL-102", 1400.0, ReclaimedPrizeCustodyStatus.HELD_BY_CAJA, 2_000L),
            samplePrize("p3", "FAC-003", "BOL-103", 350.0, ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM, 3_000L),
            samplePrize("p4", "FAC-004", "BOL-104", 500.0, ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER, 4_000L)
        )
        val returns = listOf(
            sampleReturnInvoice("r1", "DEV-PRM-20261215-0001", "p3", "FAC-003", "BOL-103", 350.0, ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM, 3_500L),
            sampleReturnInvoice("r2", "DEV-PRM-20261215-0002", "p4", "FAC-004", "BOL-104", 500.0, ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER, 4_500L),
            sampleReturnInvoice("r3", "DEV-PRM-20261215-0003", "p1", "FAC-001", "BOL-101", 700.0, ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN, 1_500L)
        )

        val allSnapshot = ReclaimedPrizeMovementReportEngine.buildMovementReport(
            reclaimedPrizes = prizes,
            returnInvoices = returns,
            filter = ReclaimedMovementReportFilter.ALL
        )

        assertEquals(4, allSnapshot.summary.totalReclaimedCount)
        assertEquals(2950.0, allSnapshot.summary.totalReclaimedAmount, 0.001)
        assertEquals(1, allSnapshot.summary.heldByAdminCount)
        assertEquals(700.0, allSnapshot.summary.heldByAdminAmount, 0.001)
        assertEquals(1, allSnapshot.summary.deliveredToCajaCount)
        assertEquals(1400.0, allSnapshot.summary.deliveredToCajaAmount, 0.001)
        assertEquals(1, allSnapshot.summary.pendingReturnInvoicesCount)
        assertEquals(350.0, allSnapshot.summary.pendingReturnInvoicesAmount, 0.001)
        assertEquals(1, allSnapshot.summary.confirmedReturnInvoicesCount)
        assertEquals(500.0, allSnapshot.summary.confirmedReturnInvoicesAmount, 0.001)
        assertEquals(1, allSnapshot.summary.cancelledReturnInvoicesCount)
        assertEquals(700.0, allSnapshot.summary.cancelledReturnInvoicesAmount, 0.001)
        assertEquals(7, allSnapshot.filteredRows.size)

        val pendingOnly = ReclaimedPrizeMovementReportEngine.buildMovementReport(
            reclaimedPrizes = prizes,
            returnInvoices = returns,
            filter = ReclaimedMovementReportFilter.PENDIENTES_CONFIRMAR
        )
        assertEquals(1, pendingOnly.filteredRows.size)
        assertEquals(ReclaimedPrizeMovementType.DEVOLUCION_PENDIENTE, pendingOnly.filteredRows.first().type)
        assertEquals("DEV-PRM-20261215-0001", pendingOnly.filteredRows.first().documentFolio)

        val searchByReturnFolio = ReclaimedPrizeMovementReportEngine.buildMovementReport(
            reclaimedPrizes = prizes,
            returnInvoices = returns,
            filter = ReclaimedMovementReportFilter.DEVOLUCIONES,
            searchQuery = "DEV-PRM-20261215-0002"
        )
        assertEquals(1, searchByReturnFolio.filteredRows.size)
        assertEquals(ReclaimedPrizeMovementType.DEVOLUCION_CONFIRMADA, searchByReturnFolio.filteredRows.first().type)

        val tz = TimeZone.getTimeZone("America/Managua")
        val invoiceLines = ReclaimedPrizeMovementReportEngine.buildReturnInvoicePrintableLines(returns.first(), tz)
        assertTrue(invoiceLines.any { it.contains("DEV-PRM-20261215-0001") })
        assertTrue(invoiceLines.any { it.contains("BOL-103") })

        val reportLines = ReclaimedPrizeMovementReportEngine.buildMovementReportPrintableLines(
            snapshot = allSnapshot,
            periodLabel = "Hoy",
            adminName = "Carlos Admin",
            timeZone = tz
        )
        assertTrue(reportLines.any { it.contains("DEV-PRM-20261215-0001") })
        assertTrue(reportLines.any { it.contains("FAC-002") })
    }
}
