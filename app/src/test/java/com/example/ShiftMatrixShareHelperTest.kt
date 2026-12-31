package com.example

import com.example.data.local.*
import com.example.ui.components.NumberMatrixCellSummary
import com.example.ui.components.ShiftMatrixShareHelper
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ShiftMatrixShareHelperTest {

    private val tz = TimeZone.getTimeZone("America/Managua")

    private fun sampleDraw() = DrawEntity(
        id = "d_11am",
        tenantId = "tenant_internal_hq",
        name = "Diaria 11 AM",
        colorHex = 0xFF0F766EL,
        cutoffTime = "11:00",
        payoutMultiplier = 70.0
    )

    private fun sampleBooth() = BoothEntity(
        id = "b1",
        boothCode = "PST-0001",
        tenantId = "tenant_internal_hq",
        adminId = "adm1",
        name = "Puesto Central",
        location = "Managua",
        assignedSellerId = "sel1",
        salesLimit = 500.0,
        baselineSalesLimit = 500.0,
        permittedDrawIdsCsv = "d_11am"
    )

    private fun sampleSeller() = UserEntity(
        id = "sel1",
        tenantId = "tenant_internal_hq",
        username = "ana",
        fullName = "Ana Vendedora",
        role = UserRole.SELLER.name,
        passwordHash = "h",
        passwordSalt = "s",
        twoFactorCode = "123456"
    )

    @Test
    fun buildWhatsAppMatrixText_formatsTotalsAndSortedNumbersCleanly() {
        val matrix = mapOf(
            "45" to NumberMatrixCellSummary(
                number = "45",
                totalAmount = 120.0,
                totalEquivalentPrize = 8400.0,
                playCount = 3,
                tickets = emptyList()
            ),
            "07" to NumberMatrixCellSummary(
                number = "07",
                totalAmount = 50.5,
                totalEquivalentPrize = 3535.0,
                playCount = 2,
                tickets = emptyList()
            )
        )

        val text = ShiftMatrixShareHelper.buildWhatsAppMatrixText(
            brandName = "Rifa Corporativa",
            draw = sampleDraw(),
            displayDate = "04/12/2026",
            booth = sampleBooth(),
            seller = sampleSeller(),
            matrixMap = matrix,
            generatedAtMillis = 1_764_867_600_000L,
            timeZone = tz
        )

        assertTrue(text.contains("MATRIZ DE VENTA — TURNO FINALIZADO"))
        assertTrue(text.contains("Diaria 11 AM"))
        assertTrue(text.contains("Puesto Central (PST-0001)"))
        assertTrue(text.contains("Ana Vendedora"))
        assertTrue(text.contains("C$ 171"))
        assertTrue(text.contains("2 / 100"))
        assertTrue(text.contains("#07: C$51"))
        assertTrue(text.contains("#45: C$120"))
        assertTrue(text.indexOf("#07:") < text.indexOf("#45:"))
    }

    @Test
    fun buildWhatsAppMatrixText_handlesEmptySalesGracefully() {
        val text = ShiftMatrixShareHelper.buildWhatsAppMatrixText(
            brandName = "Rifa Corporativa",
            draw = sampleDraw(),
            displayDate = "04/12/2026",
            booth = sampleBooth(),
            seller = sampleSeller(),
            matrixMap = emptyMap(),
            generatedAtMillis = 1_764_867_600_000L,
            timeZone = tz
        )

        assertTrue(text.contains("C$ 0"))
        assertTrue(text.contains("Sin ventas registradas en este turno"))
    }
}
