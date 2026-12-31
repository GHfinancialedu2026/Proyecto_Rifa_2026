package com.example

import com.example.data.local.*
import com.example.data.repository.SellerNegativeCajaAlertEngine
import com.example.security.SecurityConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class SellerNegativeCajaAlertEngineTest {

    @Test
    fun evaluateSellersAfterWinningDeclaration_detectsNegativeBalanceIncludingPrizesAndPercentageEarnings() {
        val tz = TimeZone.getTimeZone("America/Managua")
        val nowMs = 1797343200000L // 2026-12-15 08:00 local

        val admin = UserEntity(
            id = "admin-1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = "admin1",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "000000",
            fullName = "Carlos Admin",
            role = UserRole.ADMINISTRATOR.name
        )
        val sellerPct = UserEntity(
            id = "seller-1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = "vendedora1",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "000000",
            fullName = "María Vendedora",
            role = UserRole.SELLER.name,
            compensationType = CompensationType.PERCENTAGE.name,
            commissionPct = 10.0,
            administratorId = admin.id
        )
        val sellerHealthy = UserEntity(
            id = "seller-2",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = "vendedora2",
            passwordHash = "h",
            passwordSalt = "s",
            twoFactorCode = "000000",
            fullName = "Lucía Vendedora",
            role = UserRole.SELLER.name,
            compensationType = CompensationType.PERCENTAGE.name,
            commissionPct = 10.0,
            administratorId = admin.id
        )

        val draw = DrawEntity(
            id = "draw-1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            name = "Diaria 11AM",
            colorHex = 0xFF006D77,
            cutoffTime = "11:00",
            payoutMultiplier = 80.0,
            winningNumber = "25",
            isClosed = true
        )

        val boothNeg = BoothEntity(
            id = "booth-neg",
            boothCode = "PST-0001",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = admin.id,
            name = "Puesto Mercado",
            location = "Centro",
            assignedSellerId = sellerPct.id,
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = draw.id
        )
        val boothPos = BoothEntity(
            id = "booth-pos",
            boothCode = "PST-0002",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = admin.id,
            name = "Puesto Norte",
            location = "Norte",
            assignedSellerId = sellerHealthy.id,
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = draw.id
        )

        // Booth Neg: Sales = C$ 500, Winning prize = C$ 800, 10% commission = C$ 50
        // Balance = 500 - 800 - 50 = -C$ 350 -> requires C$ 350 from Admin
        // Booth Pos: Sales = C$ 500, Winning prize = C$ 0, 10% commission = C$ 50
        // Balance = +C$ 450 -> healthy / recovered
        val finishedRecords = listOf(
            FinishedDrawRecordEntity(
                id = "${draw.id}_${boothNeg.id}_${sellerPct.id}_2026-12-15",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = draw.id,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = 80.0,
                raffleName = "La Suerte",
                boothId = boothNeg.id,
                boothName = boothNeg.name,
                adminId = admin.id,
                adminName = admin.fullName,
                sellerId = sellerPct.id,
                sellerName = sellerPct.fullName,
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-12-15",
                shiftDateMillis = nowMs,
                totalSold = 500.0,
                playCount = 5,
                winningNumber = "25",
                equivalentPrize = 800.0,
                winningPlayCount = 1,
                finalizedAt = nowMs
            ),
            FinishedDrawRecordEntity(
                id = "${draw.id}_${boothPos.id}_${sellerHealthy.id}_2026-12-15",
                tenantId = SecurityConstants.TENANT_INTERNAL,
                drawId = draw.id,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = 80.0,
                raffleName = "La Suerte",
                boothId = boothPos.id,
                boothName = boothPos.name,
                adminId = admin.id,
                adminName = admin.fullName,
                sellerId = sellerHealthy.id,
                sellerName = sellerHealthy.fullName,
                sellerRole = UserRole.SELLER.name,
                shiftDayKey = "2026-12-15",
                shiftDateMillis = nowMs,
                totalSold = 500.0,
                playCount = 5,
                winningNumber = "25",
                equivalentPrize = 0.0,
                winningPlayCount = 0,
                finalizedAt = nowMs
            )
        )

        val result = SellerNegativeCajaAlertEngine.evaluateSellersAfterWinningDeclaration(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            declaredDrawName = draw.name,
            declaredDateKey = "2026-12-15",
            declaredWinningNumber = "25",
            users = listOf(admin, sellerPct, sellerHealthy),
            draws = listOf(draw),
            booths = listOf(boothNeg, boothPos),
            tickets = emptyList(),
            dailyRegistry = emptyList(),
            persistedFinishedRecords = finishedRecords,
            invoices = emptyList(),
            rotatorCashCollections = emptyList(),
            winningNumberSales = emptyList(),
            serverNowMillis = nowMs,
            timeZone = tz
        )

        assertEquals(1, result.negativeFindings.size)
        assertTrue(boothPos.id in result.recoveredBoothIds)

        val finding = result.negativeFindings.first()
        assertEquals(boothNeg.id, finding.boothId)
        assertEquals(sellerPct.id, finding.sellerId)
        assertEquals(500.0, finding.totalPendingSales, 0.01)
        assertEquals(800.0, finding.totalPendingPrizes, 0.01)
        assertEquals(50.0, finding.sellerCommissionAmount, 0.01)
        assertEquals(-350.0, finding.rawBalanceAfterCommission, 0.01)
        assertEquals(350.0, finding.requiredCashAmount, 0.01)

        val msg = finding.buildPriorityAlertMessage()
        assertTrue(msg.contains("SALDO NEGATIVO EN CAJA"))
        assertTrue(msg.contains("C$ 350"))
        assertTrue(msg.contains("C$ 800"))
        assertTrue(msg.contains("C$ 50"))
        assertTrue(msg.contains("ganancia por porcentaje"))
    }

    @Test
    fun canAdminCloseNegativeCajaAlert_unlocksOnlyAfterPayoutInvoiceGenerated() {
        val alertTime = 1797343200000L
        val alert = FraudAnomalyAlertEntity(
            id = "alert-neg-1",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            boothId = "booth-neg",
            sellerId = "seller-1",
            severity = SellerNegativeCajaAlertEngine.SEVERITY_CRITICAL,
            category = SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA,
            message = "SALDO NEGATIVO EN CAJA",
            isResolved = false,
            createdAt = alertTime
        )

        // 1. No invoices yet -> cannot close
        org.junit.Assert.assertFalse(
            SellerNegativeCajaAlertEngine.canAdminCloseNegativeCajaAlert(alert, emptyList())
        )

        // 2. Old negative invoice before the alert -> cannot close
        val oldInvoice = CollectionInvoiceEntity(
            invoiceFolio = "FAC-OLD",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = "admin-1",
            adminName = "Admin",
            boothId = "booth-neg",
            boothName = "Puesto Mercado",
            sellerId = "seller-1",
            sellerName = "María",
            isNegativeBalance = true,
            adminNegativeCoverAmount = 200.0,
            adminCashOutflowAmount = 200.0,
            createdAt = alertTime - 60_000L
        )
        org.junit.Assert.assertFalse(
            SellerNegativeCajaAlertEngine.canAdminCloseNegativeCajaAlert(alert, listOf(oldInvoice))
        )

        // 3. Positive inflow invoice (not sending cash to seller) -> cannot close
        val positiveInvoice = CollectionInvoiceEntity(
            invoiceFolio = "FAC-POS",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = "admin-1",
            adminName = "Admin",
            boothId = "booth-neg",
            boothName = "Puesto Mercado",
            sellerId = "seller-1",
            sellerName = "María",
            isNegativeBalance = false,
            adminNegativeCoverAmount = 0.0,
            adminCashOutflowAmount = 0.0,
            adminCashInflowAmount = 150.0,
            createdAt = alertTime + 10_000L
        )
        org.junit.Assert.assertFalse(
            SellerNegativeCajaAlertEngine.canAdminCloseNegativeCajaAlert(alert, listOf(oldInvoice, positiveInvoice))
        )

        // 4. Negative-balance payout invoice generated after alert -> UNLOCKS closing!
        val payoutInvoice = CollectionInvoiceEntity(
            invoiceFolio = "FAC-NEG-2026",
            tenantId = SecurityConstants.TENANT_INTERNAL,
            adminId = "admin-1",
            adminName = "Admin",
            boothId = "booth-neg",
            boothName = "Puesto Mercado",
            sellerId = "seller-1",
            sellerName = "María",
            isNegativeBalance = true,
            adminNegativeCoverAmount = 350.0,
            adminCashOutflowAmount = 350.0,
            status = CollectionInvoiceStatus.PENDING_COLLECTION.name,
            createdAt = alertTime + 30_000L
        )
        assertTrue(
            SellerNegativeCajaAlertEngine.canAdminCloseNegativeCajaAlert(
                alert,
                listOf(oldInvoice, positiveInvoice, payoutInvoice)
            )
        )
        val matched = SellerNegativeCajaAlertEngine.findCoveringPayoutInvoiceForAlert(
            alert,
            listOf(oldInvoice, positiveInvoice, payoutInvoice)
        )
        assertEquals("FAC-NEG-2026", matched?.invoiceFolio)
    }
}

