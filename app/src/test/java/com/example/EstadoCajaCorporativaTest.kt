package com.example

import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.FinishedDrawSnapshotBuilder
import com.example.security.SecurityConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EstadoCajaCorporativaTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Managua")

    private fun millisAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(tz).apply {
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleInternalDraw(id: String = "draw_internal_1", cutoffTime: String = "11:00"): DrawEntity {
        return DrawEntity(
            id = id,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Diaria 11:00 AM",
            colorHex = 0xFF1E88E5L,
            cutoffTime = cutoffTime,
            payoutMultiplier = 70.0
        )
    }

    private fun sampleExternalDraw(id: String = "draw_ext_1", cutoffTime: String = "11:00"): DrawEntity {
        return DrawEntity(
            id = id,
            tenantId = "tenant_external_demo",
            name = "Rifa Externa 11:00 AM",
            colorHex = 0xFF43A047L,
            cutoffTime = cutoffTime,
            payoutMultiplier = 70.0
        )
    }

    private fun sampleUser(id: String, role: UserRole, tenantId: String, adminId: String = ""): UserEntity {
        return UserEntity(
            id = id,
            tenantId = tenantId,
            fullName = "User $id",
            username = id,
            passwordHash = "hash",
            passwordSalt = "salt",
            twoFactorCode = "123456",
            role = role.name,
            administratorId = adminId
        )
    }

    private fun sampleBooth(id: String, tenantId: String, adminId: String, sellerId: String, drawId: String): BoothEntity {
        return BoothEntity(
            id = id,
            tenantId = tenantId,
            name = "Puesto $id",
            location = "Managua",
            adminId = adminId,
            assignedSellerId = sellerId,
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = drawId
        )
    }

    private fun sampleTicket(
        id: String,
        tenantId: String,
        drawId: String,
        boothId: String,
        sellerId: String,
        amount: Double,
        createdAt: Long,
        shiftState: ShiftAccountingState = ShiftAccountingState.ACTIVE_TRANSIT
    ): TicketSaleEntity {
        return TicketSaleEntity(
            id = id,
            tenantId = tenantId,
            drawId = drawId,
            boothId = boothId,
            sellerId = sellerId,
            customerNameEnc = "enc_name",
            customerPhoneEnc = "enc_phone",
            number = "25",
            amount = amount,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "qr_$id",
            physicalPrinted = true,
            shiftState = shiftState.name,
            createdAt = createdAt
        )
    }

    @Test
    fun internalDrawWithSales_startsPendingCajaPayment_andRemainsPendingAfterAdminCollection() {
        val saleTime = millisAt(2026, 12, 4, 10, 30)
        val afterCutoff = millisAt(2026, 12, 4, 11, 5)
        val dayKey = FinishedDrawSnapshotBuilder.dayKeyOf(saleTime, tz)

        val draw = sampleInternalDraw()
        val admin = sampleUser("adm_1", UserRole.ADMINISTRATOR, SecurityConstants.TENANT_INTERNAL)
        val seller = sampleUser("sel_1", UserRole.SELLER, SecurityConstants.TENANT_INTERNAL, adminId = admin.id)
        val booth = sampleBooth("booth_1", SecurityConstants.TENANT_INTERNAL, admin.id, seller.id, draw.id)
        val ticket = sampleTicket(
            id = "t1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            boothId = booth.id,
            sellerId = seller.id,
            amount = 250.0,
            createdAt = saleTime,
            shiftState = ShiftAccountingState.CLOSED_RECEIVABLE
        )

        // 1. Cutoff finishes -> snapshot created with "Pendiente de pagar a Caja"
        val initialSnapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            draws = listOf(draw),
            booths = listOf(booth),
            users = listOf(admin, seller),
            tickets = listOf(ticket),
            existingSnapshots = emptyList(),
            serverNowMillis = afterCutoff,
            timeZone = tz
        )
        assertEquals(1, initialSnapshots.size)
        val snap = initialSnapshots.first()
        assertEquals(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, snap.cajaPaymentStatus)
        assertEquals("Pendiente de pagar a Caja", snap.cajaPaymentStatusEnum.labelEs)
        assertNull(snap.paidToCajaAt)

        // 2. Administrator collects money from Seller -> collectionStatus becomes COLLECTED,
        //    but Estado Caja Corporativa MUST remain "Pendiente de pagar a Caja"
        val collectedTicket = ticket.copy(shiftState = ShiftAccountingState.SETTLED.name)
        val collectedExisting = snap.copy(collectionStatus = FinishedDrawSnapshotBuilder.STATUS_COLLECTED)
        val afterAdminCollectionSnapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            draws = listOf(draw),
            booths = listOf(booth),
            users = listOf(admin, seller),
            tickets = listOf(collectedTicket),
            existingSnapshots = listOf(collectedExisting),
            serverNowMillis = afterCutoff + 60_000L,
            timeZone = tz
        )
        val afterAdminSnap = afterAdminCollectionSnapshots.first()
        assertEquals(FinishedDrawSnapshotBuilder.STATUS_COLLECTED, afterAdminSnap.collectionStatus)
        assertEquals(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, afterAdminSnap.cajaPaymentStatus)
        assertTrue(afterAdminSnap.isPendingCajaPayment)

        val (dailyStatusAfterAdmin, dailyPaidAtAfterAdmin) = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDailyDraw(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            drawDateKey = dayKey,
            finishedRecords = afterAdminCollectionSnapshots,
            tickets = listOf(collectedTicket),
            timeZone = tz
        )
        assertEquals(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, dailyStatusAfterAdmin)
        assertNull(dailyPaidAtAfterAdmin)

        val drawStatusAfterAdmin = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(
            draw = draw,
            finishedRecords = afterAdminCollectionSnapshots,
            tickets = listOf(collectedTicket),
            timeZone = tz
        )
        assertEquals(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, drawStatusAfterAdmin)

        // 3. Administrator delivers money to Caja -> transitions to PAID_TO_CAJA ("Pagado a Caja")
        val deliveredAt = afterCutoff + 3_600_000L
        val paidToCajaSnap = afterAdminSnap.copy(
            cajaPaymentStatus = CajaDrawPaymentStatus.PAID_TO_CAJA.name,
            paidToCajaAt = deliveredAt
        )
        val (dailyStatusAfterCaja, dailyPaidAtAfterCaja) = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDailyDraw(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            drawDateKey = dayKey,
            finishedRecords = listOf(paidToCajaSnap),
            tickets = listOf(collectedTicket),
            timeZone = tz
        )
        assertEquals(CajaDrawPaymentStatus.PAID_TO_CAJA.name, dailyStatusAfterCaja)
        assertEquals(deliveredAt, dailyPaidAtAfterCaja)

        val drawStatusAfterCaja = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(
            draw = draw,
            finishedRecords = listOf(paidToCajaSnap),
            tickets = listOf(collectedTicket),
            timeZone = tz
        )
        assertEquals(CajaDrawPaymentStatus.PAID_TO_CAJA.name, drawStatusAfterCaja)
    }

    @Test
    fun internalDrawWithMultipleBooths_remainsPendingUntilAllShiftsDeliveredToCaja() {
        val saleTime = millisAt(2026, 12, 4, 10, 15)
        val afterCutoff = millisAt(2026, 12, 4, 11, 10)
        val dayKey = FinishedDrawSnapshotBuilder.dayKeyOf(saleTime, tz)

        val draw = sampleInternalDraw()
        val admin = sampleUser("adm_1", UserRole.ADMINISTRATOR, SecurityConstants.TENANT_INTERNAL)
        val seller1 = sampleUser("sel_1", UserRole.SELLER, SecurityConstants.TENANT_INTERNAL, adminId = admin.id)
        val seller2 = sampleUser("sel_2", UserRole.SELLER, SecurityConstants.TENANT_INTERNAL, adminId = admin.id)
        val booth1 = sampleBooth("booth_1", SecurityConstants.TENANT_INTERNAL, admin.id, seller1.id, draw.id)
        val booth2 = sampleBooth("booth_2", SecurityConstants.TENANT_INTERNAL, admin.id, seller2.id, draw.id)

        val tickets = listOf(
            sampleTicket("t1", SecurityConstants.TENANT_INTERNAL, draw.id, booth1.id, seller1.id, 100.0, saleTime, ShiftAccountingState.SETTLED),
            sampleTicket("t2", SecurityConstants.TENANT_INTERNAL, draw.id, booth2.id, seller2.id, 200.0, saleTime, ShiftAccountingState.SETTLED)
        )

        val snapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            draws = listOf(draw),
            booths = listOf(booth1, booth2),
            users = listOf(admin, seller1, seller2),
            tickets = tickets,
            existingSnapshots = emptyList(),
            serverNowMillis = afterCutoff,
            timeZone = tz
        )
        assertEquals(2, snapshots.size)

        // Only first booth delivered to Caja -> draw still pending Caja payment
        val partialDelivered = listOf(
            snapshots[0].copy(cajaPaymentStatus = CajaDrawPaymentStatus.PAID_TO_CAJA.name, paidToCajaAt = afterCutoff + 5000L),
            snapshots[1]
        )
        val (partialDailyStatus, _) = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDailyDraw(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            drawId = draw.id,
            drawDateKey = dayKey,
            finishedRecords = partialDelivered,
            tickets = tickets,
            timeZone = tz
        )
        assertEquals(CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, partialDailyStatus)
        assertEquals(
            CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name,
            DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(draw, partialDelivered, tickets, tz)
        )
    }

    @Test
    fun externalRentalDraw_isExcludedFromCorporateCajaStatus() {
        val saleTime = millisAt(2026, 12, 4, 10, 15)
        val afterCutoff = millisAt(2026, 12, 4, 11, 10)
        val dayKey = FinishedDrawSnapshotBuilder.dayKeyOf(saleTime, tz)

        val extDraw = sampleExternalDraw()
        val extAdmin = sampleUser("ext_adm", UserRole.ADMINISTRATOR, extDraw.tenantId)
        val extSeller = sampleUser("ext_sel", UserRole.SELLER, extDraw.tenantId, adminId = extAdmin.id)
        val extBooth = sampleBooth("ext_booth", extDraw.tenantId, extAdmin.id, extSeller.id, extDraw.id)
        val extTicket = sampleTicket("et1", extDraw.tenantId, extDraw.id, extBooth.id, extSeller.id, 150.0, saleTime)

        val snapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = extDraw.tenantId,
            draws = listOf(extDraw),
            booths = listOf(extBooth),
            users = listOf(extAdmin, extSeller),
            tickets = listOf(extTicket),
            existingSnapshots = emptyList(),
            serverNowMillis = afterCutoff,
            timeZone = tz
        )
        assertEquals(1, snapshots.size)
        assertEquals(CajaDrawPaymentStatus.NOT_APPLICABLE.name, snapshots.first().cajaPaymentStatus)

        val (dailyStatus, paidAt) = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDailyDraw(
            tenantId = extDraw.tenantId,
            drawId = extDraw.id,
            drawDateKey = dayKey,
            finishedRecords = snapshots,
            tickets = listOf(extTicket),
            timeZone = tz
        )
        assertEquals("", dailyStatus)
        assertNull(paidAt)
        assertEquals("", DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(extDraw, snapshots, listOf(extTicket), tz))
    }
}
