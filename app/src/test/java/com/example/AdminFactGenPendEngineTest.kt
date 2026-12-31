package com.example

import com.example.data.local.*
import com.example.data.repository.AdminFactGenPendEngine
import com.example.data.repository.FactGenPendCategory
import com.example.data.repository.FactGenPendDateRangePreset
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AdminFactGenPendEngineTest {

    @Test
    fun filterAndOrganize_filtersByCategoryBoothDateRangeAndSearch() {
        val tz = TimeZone.getTimeZone("America/Managua")
        val nowMillis = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayMorning = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val fiveDaysAgo = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 5, 11, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val twentyDaysAgo = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 20, 16, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val invPendingAwaiting = CollectionInvoiceEntity(
            id = "inv-pend-1",
            invoiceFolio = "FAC-20261210-P01-AA",
            tenantId = "TENANT_INTERNAL",
            adminId = "adm1",
            adminName = "Admin Uno",
            boothId = "b1",
            boothCode = "P-01",
            boothName = "Puesto Mercado",
            sellerId = "s1",
            sellerName = "Ana Vendedora",
            finalPayableAmount = 650.0,
            status = CollectionInvoiceStatus.PENDING_COLLECTION.name,
            createdAt = todayMorning
        )
        val invPendingConfirm = CollectionInvoiceEntity(
            id = "inv-conf-1",
            invoiceFolio = "FAC-20261205-P02-BB",
            tenantId = "TENANT_INTERNAL",
            adminId = "adm1",
            adminName = "Admin Uno",
            boothId = "b2",
            boothCode = "P-02",
            boothName = "Puesto Parque",
            sellerId = "s2",
            sellerName = "Luis Vendedor",
            finalPayableAmount = 420.0,
            status = CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM.name,
            createdAt = fiveDaysAgo,
            sellerPaidAt = fiveDaysAgo + 3600_000L
        )
        val invPaid = CollectionInvoiceEntity(
            id = "inv-paid-1",
            invoiceFolio = "FAC-20261120-P01-CC",
            tenantId = "TENANT_INTERNAL",
            adminId = "adm1",
            adminName = "Admin Uno",
            boothId = "b1",
            boothCode = "P-01",
            boothName = "Puesto Mercado",
            sellerId = "s1",
            sellerName = "Ana Vendedora",
            finalPayableAmount = 900.0,
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name,
            createdAt = twentyDaysAgo,
            adminConfirmedAt = twentyDaysAgo + 1800_000L
        )
        val invDelivered = invPaid.copy(
            id = "inv-deliv-1",
            invoiceFolio = "FAC-20261205-P01-DD",
            finalPayableAmount = 300.0,
            status = CollectionInvoiceStatus.DELIVERED_TO_TREASURY.name,
            createdAt = fiveDaysAgo
        )
        val deletedInv = DeletedCollectionInvoiceEntity(
            id = "del_inv-x",
            reportFolio = "ELIM-FAC-20261210-P02-EE",
            invoiceId = "inv-x",
            invoiceFolio = "FAC-20261210-P02-EE",
            tenantId = "TENANT_INTERNAL",
            adminId = "adm1",
            adminName = "Admin Uno",
            boothId = "b2",
            boothCode = "P-02",
            boothName = "Puesto Parque",
            sellerId = "s2",
            sellerName = "Luis Vendedor",
            pendingDrawsCount = 2,
            totalSales = 500.0,
            totalPrizes = 50.0,
            finalPayableAmount = 450.0,
            restoredDrawsCount = 2,
            deletedByUserId = "adm1",
            deletedByName = "Admin Uno",
            deletedByRole = UserRole.ADMINISTRATOR.name,
            deletionReason = "Error en descuento de utilería",
            invoiceCreatedAt = todayMorning - 600_000L,
            deletedAt = todayMorning
        )

        val allInvoices = listOf(invPendingAwaiting, invPendingConfirm, invPaid, invDelivered)
        val allDeleted = listOf(deletedInv)

        // 1. ALL_TIME + PENDING_PAYMENT
        val pendingRes = AdminFactGenPendEngine.filterAndOrganize(
            invoices = allInvoices,
            deletedInvoices = allDeleted,
            category = FactGenPendCategory.PENDING_PAYMENT,
            selectedBoothId = null,
            datePreset = FactGenPendDateRangePreset.ALL_TIME,
            customStartDayKey = null,
            customEndDayKey = null,
            searchQuery = "",
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals(2, pendingRes.countPendingAll)
        assertEquals(2, pendingRes.countPaid)
        assertEquals(1, pendingRes.countDeleted)
        assertEquals(1070.0, pendingRes.totalPendingAmount, 0.01)
        assertEquals(1200.0, pendingRes.totalPaidAmount, 0.01)
        assertEquals(450.0, pendingRes.totalDeletedAmount, 0.01)
        assertEquals(1, pendingRes.visiblePendingConfirm.size)
        assertEquals(1, pendingRes.visiblePendingAwaitingSeller.size)
        assertTrue(pendingRes.visiblePaid.isEmpty())
        assertTrue(pendingRes.visibleDeleted.isEmpty())

        // 2. PAID filtered by booth b1
        val paidBooth1 = AdminFactGenPendEngine.filterAndOrganize(
            invoices = allInvoices,
            deletedInvoices = allDeleted,
            category = FactGenPendCategory.PAID,
            selectedBoothId = "b1",
            datePreset = FactGenPendDateRangePreset.ALL_TIME,
            customStartDayKey = null,
            customEndDayKey = null,
            searchQuery = "",
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals(2, paidBooth1.visiblePaid.size)
        assertEquals(1, paidBooth1.countPendingAll) // only invPendingAwaiting on b1
        assertEquals(0, paidBooth1.countDeleted)    // deletedInv is on b2

        // 3. DELETED filtered by TODAY + search query matching deletion reason
        val deletedToday = AdminFactGenPendEngine.filterAndOrganize(
            invoices = allInvoices,
            deletedInvoices = allDeleted,
            category = FactGenPendCategory.DELETED,
            selectedBoothId = null,
            datePreset = FactGenPendDateRangePreset.TODAY,
            customStartDayKey = null,
            customEndDayKey = null,
            searchQuery = "utilería",
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals(1, deletedToday.visibleDeleted.size)
        assertEquals("ELIM-FAC-20261210-P02-EE", deletedToday.visibleDeleted[0].reportFolio)

        // 4. Custom date range [2026-12-01 .. 2026-12-07] (reversed input order still works!)
        val customRange = AdminFactGenPendEngine.filterAndOrganize(
            invoices = allInvoices,
            deletedInvoices = allDeleted,
            category = FactGenPendCategory.ALL,
            selectedBoothId = null,
            datePreset = FactGenPendDateRangePreset.CUSTOM,
            customStartDayKey = "2026-12-07",
            customEndDayKey = "2026-12-01",
            searchQuery = "",
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        // Only Dec 5 records (invPendingConfirm & invDelivered) match
        assertEquals(2, customRange.countAll)
        assertEquals(1, customRange.visiblePendingConfirm.size)
        assertEquals(1, customRange.visiblePaid.size)
        assertEquals(0, customRange.visibleDeleted.size)

        // 5. Deleted entity toReport() round-trip preserves audit fields
        val report = deletedInv.toReport()
        assertEquals(deletedInv.reportFolio, report.reportFolio)
        assertEquals(deletedInv.invoiceFolio, report.invoiceFolio)
        assertEquals(deletedInv.deletionReason, report.deletionReason)
        assertEquals(450.0, report.finalPayableAmount, 0.01)
        assertEquals(UserRole.ADMINISTRATOR, report.deletedByRole)
    }
}
