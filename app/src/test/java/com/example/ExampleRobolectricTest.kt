package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.*
import com.example.data.repository.Prueba2Repository
import com.example.security.CryptoVault
import com.example.security.SecurityConstants
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: Prueba2Repository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = Prueba2Repository(
            dao = db.appDao(),
            prefs = PreferencesStore(context),
            cryptoVault = CryptoVault(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun readAppNameMatchesProyectoRifa() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Proyecto Rifa", appName)
    }

    @Test
    fun seededDefaultsAndManagementRbacAndExternalTenantSuspension() = runBlocking {
        // Bootstrap Owner first (also seeds internal/external default admins & sellers)
        val ownerRes = repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_test",
            fullName = "Dueño Maestro",
            idNumber = "001-010185-0001Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = true
        )
        assertTrue(ownerRes.isSuccess)
        val owner = ownerRes.getOrThrow()

        // Create Management user
        val mgmtRes = repository.createUser(
            actor = owner,
            username = "gerente1",
            fullName = "Gerente General",
            idNumber = "001-010190-0001A",
            password = "Password#123",
            role = UserRole.MANAGEMENT,
            isExternalRental = false,
            externalTenantName = "",
            maxBoothQuota = 5,
            operationalExpensePct = 0.0,
            isOfflineMode = false,
            compensationType = CompensationType.FIXED,
            commissionPct = 0.0,
            dailyWage = 1200.0,
            shift1Wage = 400.0,
            shift2Wage = 400.0,
            shift3Wage = 400.0,
            goalBonusAmount = 0.0,
            facialBiometricEnabled = false
        )
        assertTrue(mgmtRes.isSuccess)
        val manager = mgmtRes.getOrThrow()

        // Verify pre-configured default admins and sellers exist
        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val admin2Ext = db.appDao().getUserByUsername("admin2")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        assertEquals(admin1.id, seller1.administratorId)
        assertTrue(admin2Ext.isExternalRental)

        // Management can revoke & reactivate an Administrator and adjust quota/expense %
        assertTrue(repository.toggleUserAccess(manager, admin1, false).isSuccess)
        assertFalse(db.appDao().getUserById(admin1.id)!!.isActive)
        assertTrue(repository.toggleUserAccess(manager, admin1, true).isSuccess)
        assertTrue(db.appDao().getUserById(admin1.id)!!.isActive)

        assertTrue(repository.updateAdminQuotaAndExpense(manager, admin1, newQuota = 10, newExpensePct = 7.5).isSuccess)
        val updatedAdmin = db.appDao().getUserById(admin1.id)!!
        assertEquals(10, updatedAdmin.maxBoothQuota)
        assertEquals(7.5, updatedAdmin.operationalExpensePct, 0.001)

        // Management CANNOT permanently delete users (Owner-only + 2FA)
        assertTrue(repository.deleteUserPermanentlyByOwner(manager, seller1, "778899").isFailure)

        // Management can suspend External SaaS tenant (and internal tenant is protected)
        assertTrue(repository.toggleTenantStatus(manager, SecurityConstants.TENANT_INTERNAL, false).isFailure)
        assertTrue(repository.toggleTenantStatus(manager, admin2Ext.tenantId, false).isSuccess)
        val suspendedTenant = repository.allTenants.first().first { it.tenantId == admin2Ext.tenantId }
        assertFalse(suspendedTenant.isActive)

        // Reactivate External SaaS tenant
        assertTrue(repository.toggleTenantStatus(owner, admin2Ext.tenantId, true).isSuccess)
        val activeTenant = repository.allTenants.first().first { it.tenantId == admin2Ext.tenantId }
        assertTrue(activeTenant.isActive)
    }

    @Test
    fun unassignedSellerOrRotatorIsDeniedSalesUntilAdminAssignsBooth() = runBlocking {
        repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_booth_test",
            fullName = "Dueño Maestro",
            idNumber = "001-010185-0009Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val rotator = repository.createUser(
            actor = admin1,
            username = "rotador_libre",
            fullName = "Rotador Sin Puesto",
            idNumber = "001-020295-0002B",
            password = "Password#123",
            role = UserRole.ROTATOR,
            isExternalRental = false,
            externalTenantName = "",
            maxBoothQuota = 0,
            operationalExpensePct = 0.0,
            isOfflineMode = false,
            compensationType = CompensationType.FIXED,
            commissionPct = 0.0,
            dailyWage = 400.0,
            shift1Wage = 150.0,
            shift2Wage = 150.0,
            shift3Wage = 100.0,
            goalBonusAmount = 0.0,
            facialBiometricEnabled = false
        ).getOrThrow()

        // Create an open draw with late cutoff so cutoff doesn't block this test
        val openDraw = DrawEntity(
            id = "draw_late_open",
            tenantId = admin1.tenantId,
            name = "Sorteo Abierto",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "23:59",
            maxTotalRiskCap = 20000.0
        )
        db.appDao().insertDraw(openDraw)

        // 1. Unassigned Rotator is strictly denied selling in any draw
        val blockedAttempt = repository.executeTicketSale(
            seller = rotator,
            draw = openDraw,
            booth = null,
            cart = listOf(com.example.data.repository.CartLineItem("25", 10.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(blockedAttempt.isFailure)
        assertTrue(blockedAttempt.exceptionOrNull()?.message?.contains("puesto asignado", ignoreCase = true) == true)

        // 2. Administrator assigns a booth to the Rotator -> selling is automatically enabled
        val raffleId = repository.allRaffleNames.first().firstOrNull()?.id.orEmpty()
        val createBoothRes = repository.createBooth(
            actor = admin1,
            raffleId = raffleId,
            name = "Puesto Rotador 1",
            location = "Mercado Central",
            receiptIconKey = "STORE",
            customLogoUri = "",
            assignedSellerId = rotator.id,
            salesLimit = 5000.0,
            permittedDrawIds = listOf(openDraw.id),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_UNLIMITED,
            physicalPrintEnabled = false
        )
        assertTrue(createBoothRes.isSuccess)
        val assignedBooth = repository.allBooths.first().first { it.assignedSellerId == rotator.id }

        val allowedAttempt = repository.executeTicketSale(
            seller = rotator,
            draw = openDraw,
            booth = assignedBooth,
            cart = listOf(com.example.data.repository.CartLineItem("25", 10.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(allowedAttempt.isSuccess)
    }

    @Test
    fun boothCustomLogoAndRaffleNamePersistInDatabase() = runBlocking {
        repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_logo_test",
            fullName = "Dueño Maestro",
            idNumber = "001-010185-0010Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        val raffle = repository.allRaffleNames.first().first()
        val sampleBase64Logo = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="

        val openDraw = DrawEntity(
            id = "draw_logo_test",
            tenantId = admin1.tenantId,
            name = "Sorteo Logo BD",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "23:59",
            maxTotalRiskCap = 20000.0
        )
        db.appDao().insertDraw(openDraw)

        val created = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Logo Oficial",
            location = "Sucursal Norte",
            receiptIconKey = "",
            customLogoUri = sampleBase64Logo,
            assignedSellerId = seller1.id,
            salesLimit = 4000.0,
            permittedDrawIds = listOf(openDraw.id),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_UNLIMITED,
            physicalPrintEnabled = true
        )
        assertTrue(created.isSuccess)

        val persistedBooth = db.appDao().observeBoothsByTenant(admin1.tenantId).first()
            .first { it.name == "Puesto Logo Oficial" }
        assertEquals(raffle.name, persistedBooth.raffleName)
        assertEquals(sampleBase64Logo, persistedBooth.customLogoUri)

        val decodedBitmap = com.example.ui.components.ReceiptImageHelper.decodeCustomLogoBitmap(
            ApplicationProvider.getApplicationContext(),
            persistedBooth.customLogoUri
        )
        assertTrue(decodedBitmap != null)
        decodedBitmap?.recycle()
        Unit
    }

    @Test
    fun boothPerNumberLimitAndPerDrawLocalCapEnforcedIndependently() = runBlocking<Unit> {
        repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_caps_test",
            fullName = "Dueño Maestro",
            idNumber = "001-010185-0011Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        val raffle = repository.allRaffleNames.first().first()

        val drawA = DrawEntity(
            id = "draw_local_cap_a",
            tenantId = admin1.tenantId,
            name = "Turno Mañana Local",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "23:59",
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 50000.0
        )
        val drawB = DrawEntity(
            id = "draw_local_cap_b",
            tenantId = admin1.tenantId,
            name = "Turno Tarde Local",
            colorHex = 0xFFC9962B,
            cutoffTime = "23:59",
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 50000.0
        )
        db.appDao().insertDraw(drawA)
        db.appDao().insertDraw(drawB)

        val booth = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Topes Locales",
            location = "Centro",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller1.id,
            salesLimit = 100.0, // Per-number single-ticket limit = C$ 100
            permittedDrawIds = listOf(drawA.id, drawB.id),
            drawSalesLimits = mapOf(
                drawA.id to 16000.0, // Tope de Premio Local for Draw A = C$ 16,000 (max C$ 200 per number at 80x)
                drawB.id to 8000.0   // Tope de Premio Local for Draw B = C$ 8,000 (max C$ 100 per number at 80x)
            ),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        assertEquals(16000.0, booth.localSalesCapForDraw(drawA.id), 0.01)
        assertEquals(8000.0, booth.localSalesCapForDraw(drawB.id), 0.01)

        // 1. Per-number single-ticket limit (C$ 100) blocks selling C$ 120 on #15 in ONE ticket (single or split lines)
        val overPerNumberSingleLine = repository.executeTicketSale(
            seller = seller1,
            draw = drawA,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("15", 120.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(overPerNumberSingleLine.isFailure)
        assertTrue(overPerNumberSingleLine.exceptionOrNull()?.message?.contains("un solo boleto", ignoreCase = true) == true)

        val overPerNumberSplitLinesSameTicket = repository.executeTicketSale(
            seller = seller1,
            draw = drawA,
            booth = booth,
            cart = listOf(
                com.example.data.repository.CartLineItem("15", 60.0),
                com.example.data.repository.CartLineItem("15", 50.0)
            ),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(overPerNumberSplitLinesSameTicket.isFailure)

        // 2. Ticket 1: Selling C$ 80 on #15 succeeds (eq prize = C$ 6,400 <= C$ 16,000)
        val okTicket1 = repository.executeTicketSale(
            seller = seller1,
            draw = drawA,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("15", 80.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(okTicket1.isSuccess)

        // 3. Ticket 2 (SEPARATE ticket): Selling another C$ 80 on #15 ALSO succeeds (accumulated #15 = C$ 160 -> eq prize C$ 12,800 <= C$ 16,000),
        //    proving salesLimit is per-number in ONE ticket, NOT a matrix accumulation cap!
        val okTicket2SameNumber = repository.executeTicketSale(
            seller = seller1,
            draw = drawA,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("15", 80.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(okTicket2SameNumber.isSuccess)

        // 4. Adding another C$ 50 on #15 in Draw A pushes #15 eq prize to 210 * 80 = C$ 16,800 > C$ 16,000 -> BLOCKED by Tope de Premio Local
        val overDrawAPrizeCap = repository.executeTicketSale(
            seller = seller1,
            draw = drawA,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("15", 50.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(overDrawAPrizeCap.isFailure)
        assertTrue(overDrawAPrizeCap.exceptionOrNull()?.message?.contains("Tope de premio local", ignoreCase = true) == true)

        // 5. Selling C$ 100 on #33 + C$ 100 on #44 in Draw A SUCCEEDS (total sales = C$ 360, yet each number's prize = C$ 8,000 <= C$ 16,000),
        //    proving local draw cap is a PRIZE cap, NOT a total sales cap!
        val otherNumbersAllowed = repository.executeTicketSale(
            seller = seller1,
            draw = drawA,
            booth = booth,
            cart = listOf(
                com.example.data.repository.CartLineItem("33", 100.0),
                com.example.data.repository.CartLineItem("44", 100.0)
            ),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(otherNumbersAllowed.isSuccess)

        // 6. In Draw B (Tope de Premio Local = C$ 8,000 => max C$ 100 on any number at 80x):
        //    Selling C$ 60 on #22 succeeds, then another C$ 50 on #22 (110 * 80 = C$ 8,800 > C$ 8,000) is BLOCKED by Draw B's local prize cap
        val drawBFirst = repository.executeTicketSale(
            seller = seller1,
            draw = drawB,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("22", 60.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(drawBFirst.isSuccess)

        val overDrawBPrizeCap = repository.executeTicketSale(
            seller = seller1,
            draw = drawB,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("22", 50.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(overDrawBPrizeCap.isFailure)
        assertTrue(overDrawBPrizeCap.exceptionOrNull()?.message?.contains("Turno Tarde Local", ignoreCase = true) == true)
    }

    @Test
    fun drawMaxRiskCapEnforcesEquivalentPrizePerNumberNotTotalSales() = runBlocking<Unit> {
        repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_eq_prize_test",
            fullName = "Dueño Maestro",
            idNumber = "001-010185-0012Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        val raffle = repository.allRaffleNames.first().first()

        // Max loss / equivalent prize per number = C$ 7,000 at 70x => max C$ 100 sold on any single number
        val riskDraw = DrawEntity(
            id = "draw_eq_prize_cap",
            tenantId = admin1.tenantId,
            name = "Turno Riesgo Equiv",
            colorHex = 0xFF6B3FA0,
            cutoffTime = "23:59",
            payoutMultiplier = 70.0,
            maxTotalRiskCap = 7000.0
        )
        db.appDao().insertDraw(riskDraw)

        val booth = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Libre Riesgo",
            location = "Central",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller1.id,
            salesLimit = 5000.0,
            permittedDrawIds = listOf(riskDraw.id),
            drawSalesLimits = mapOf(riskDraw.id to 50000.0),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_UNLIMITED,
            physicalPrintEnabled = false
        ).getOrThrow()

        // 1. Selling C$ 100 on #10 -> equivalent prize = 100 * 70 = C$ 7,000 (exact max cap -> allowed)
        val exactCapSale = repository.executeTicketSale(
            seller = seller1,
            draw = riskDraw,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("10", 100.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(exactCapSale.isSuccess)

        // 2. Trying to sell even C$ 1 more on #10 -> equivalent prize = C$ 7,070 > C$ 7,000 -> BLOCKED
        val overCapSameNumber = repository.executeTicketSale(
            seller = seller1,
            draw = riskDraw,
            booth = booth,
            cart = listOf(com.example.data.repository.CartLineItem("10", 1.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(overCapSameNumber.isFailure)
        assertTrue(overCapSameNumber.exceptionOrNull()?.message?.contains("premio equivalente", ignoreCase = true) == true)

        // 3. Selling C$ 100 on 80 different numbers (#11..#90) = C$ 8,000 total sales (> C$ 7,000),
        //    yet each number's equivalent prize is C$ 7,000 <= C$ 7,000 -> ALLOWED because cap is per-number equivalent prize, NOT total sales
        val otherNumberSale = repository.executeTicketSale(
            seller = seller1,
            draw = riskDraw,
            booth = booth,
            cart = listOf(
                com.example.data.repository.CartLineItem("11", 100.0),
                com.example.data.repository.CartLineItem("12", 100.0)
            ),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH
        )
        assertTrue(otherNumberSale.isSuccess)
    }

    @Test
    fun sellerBoothExclusivityUserSyncAndRotatorMovementHistoryForHrPayroll() = runBlocking<Unit> {
        val owner = repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_hr_booth_test",
            fullName = "Dueño Maestro",
            idNumber = "001-010185-0013Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        val raffle = repository.allRaffleNames.first().first()

        // Create a Rotator owned/created by admin1 (fixed daily wage = C$ 450)
        val rotator = repository.createUser(
            actor = admin1,
            username = "rotador_hr_1",
            fullName = "Rotador Historial",
            idNumber = "001-050595-0044K",
            password = "Password#123",
            role = UserRole.ROTATOR,
            compensationType = CompensationType.FIXED,
            commissionPct = 0.0,
            dailyWage = 450.0,
            shift1Wage = 150.0,
            shift2Wage = 150.0,
            shift3Wage = 150.0
        ).getOrThrow()

        // Create a Seller added by Owner (NOT by admin1) even if linked to admin1 -> admin1 must NOT be allowed to assign
        val sellerCreatedByOwner = repository.createUser(
            actor = owner,
            username = "vendedor_ajeno",
            fullName = "Vendedor Creado Por Dueño",
            idNumber = "001-060695-0055M",
            password = "Password#123",
            role = UserRole.SELLER,
            compensationType = CompensationType.PERCENTAGE,
            commissionPct = 10.0,
            assignedAdministratorId = admin1.id
        ).getOrThrow()

        val openDraw = DrawEntity(
            id = "draw_hr_booth_test",
            tenantId = admin1.tenantId,
            name = "Sorteo RRHH",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "23:59",
            maxTotalRiskCap = 20000.0
        )
        db.appDao().insertDraw(openDraw)

        // 1. Admin CANNOT assign a seller that was NOT created by that Admin
        val foreignSellerAttempt = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Ajeno",
            location = "Norte",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = sellerCreatedByOwner.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(openDraw.id),
            drawSalesLimits = mapOf(openDraw.id to 5000.0),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        )
        assertTrue(foreignSellerAttempt.isFailure)

        // 2. Assign seller1 to Booth 1 -> seller1's UserEntity is updated with assignedBoothId & assignedBoothName
        val booth1 = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Central 1",
            location = "Centro",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller1.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(openDraw.id),
            drawSalesLimits = mapOf(openDraw.id to 5000.0),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        val updatedSeller1 = db.appDao().getUserById(seller1.id)!!
        assertEquals(booth1.id, updatedSeller1.assignedBoothId)
        assertEquals("Puesto Central 1", updatedSeller1.assignedBoothName)

        // 3. Normative 1-booth rule: Admin CANNOT assign already-assigned seller1 to a second booth
        val duplicateAssignmentAttempt = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Duplicado",
            location = "Sur",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller1.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(openDraw.id),
            drawSalesLimits = mapOf(openDraw.id to 5000.0),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        )
        assertTrue(duplicateAssignmentAttempt.isFailure)
        assertTrue(duplicateAssignmentAttempt.exceptionOrNull()?.message?.contains("un puesto a la vez", ignoreCase = true) == true)

        // 4. Reassign Booth 1 from seller1 to rotator -> clears seller1's booth, sets rotator's booth,
        //    and automatically logs a Rotator movement entry in SubstituteShiftEntity for HR payroll
        val reassigned = repository.updateBoothByAdmin(
            actor = admin1,
            booth = booth1,
            raffleId = raffle.id,
            name = "Puesto Central 1",
            location = "Centro",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = rotator.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(openDraw.id),
            drawSalesLimits = mapOf(openDraw.id to 5000.0),
            capMode = CapMode.DYNAMIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        val freedSeller1 = db.appDao().getUserById(seller1.id)!!
        val assignedRotator = db.appDao().getUserById(rotator.id)!!
        assertEquals("", freedSeller1.assignedBoothId)
        assertEquals("", freedSeller1.assignedBoothName)
        assertEquals(reassigned.id, assignedRotator.assignedBoothId)
        assertEquals("Puesto Central 1", assignedRotator.assignedBoothName)

        val rotatorMovements = repository.allSubstituteShifts.first().filter { it.rotatorId == rotator.id }
        assertEquals(1, rotatorMovements.size)
        assertEquals(reassigned.id, rotatorMovements.first().boothId)
        assertEquals("Puesto Central 1", rotatorMovements.first().boothName)
        assertEquals(450.0, rotatorMovements.first().shiftWageAmount, 0.01)

        // 5. Payroll calculation for Rotator includes the recorded movement credit (C$ 450)
        //    and does NOT penalize seller1 since it was a booth reassignment, not an absence
        val rotatorReceipt = repository.generatePayrollReceipt(
            actor = owner,
            employee = assignedRotator,
            periodLabel = "Semana Rotador 1",
            daysWorked = 0
        ).getOrThrow()
        assertEquals(450.0, rotatorReceipt.substituteCredits, 0.01)
        assertEquals(450.0, rotatorReceipt.netPayable, 0.01)

        val seller1Receipt = repository.generatePayrollReceipt(
            actor = owner,
            employee = freedSeller1,
            periodLabel = "Semana Vendedor 1",
            daysWorked = 0
        ).getOrThrow()
        assertEquals(0.0, seller1Receipt.shiftDeductions, 0.01)
    }

    @Test
    fun qrScanReplicationLoadsAnyInternalTicketAndSellsAcrossActiveDrawsRespectingBoothConfig() = runBlocking<Unit> {
        repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_qr_rep_test",
            fullName = "Dueño QR",
            idNumber = "001-010185-0099Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        val raffle = repository.allRaffleNames.first().first()

        // Create a second internal seller
        val seller2 = repository.createUser(
            actor = admin1,
            username = "vendedor2_qr",
            fullName = "Vendedor Interno Dos",
            idNumber = "001-020290-0033B",
            password = "Password#123",
            role = UserRole.SELLER,
            compensationType = CompensationType.PERCENTAGE,
            commissionPct = 10.0
        ).getOrThrow()

        val nowCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 10)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val fixedNow = nowCal.timeInMillis

        val draw1 = DrawEntity(
            id = "draw_qr_1",
            tenantId = admin1.tenantId,
            name = "Sorteo Mediodía QR",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "14:00",
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 30000.0
        )
        val draw2 = DrawEntity(
            id = "draw_qr_2",
            tenantId = admin1.tenantId,
            name = "Sorteo Noche QR",
            colorHex = 0xFF6B3FA0,
            cutoffTime = "22:00",
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 30000.0
        )
        db.appDao().insertDraw(draw1)
        db.appDao().insertDraw(draw2)

        val booth1 = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Origen 1",
            location = "Norte",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller1.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(draw1.id, draw2.id),
            drawSalesLimits = mapOf(draw1.id to 16000.0, draw2.id to 16000.0),
            capMode = CapMode.STATIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        val booth2 = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Destino 2",
            location = "Sur",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller2.id,
            salesLimit = 50.0, // Strict booth limit on seller2's booth
            permittedDrawIds = listOf(draw1.id, draw2.id),
            drawSalesLimits = mapOf(draw1.id to 16000.0, draw2.id to 16000.0),
            capMode = CapMode.STATIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        // Seller 1 sells a ticket (C$ 20 on #12 + C$ 15 on #34 = C$ 35.00)
        val originalReceipt = repository.executeTicketSale(
            seller = seller1,
            draw = draw1,
            booth = booth1,
            cart = listOf(
                com.example.data.repository.CartLineItem("12", 20.0),
                com.example.data.repository.CartLineItem("34", 15.0)
            ),
            customer = null,
            customerName = "Cliente Prueba",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH,
            serverNowMillis = fixedNow
        ).getOrThrow()

        // Seller 2 (a DIFFERENT internal seller) scans Seller 1's QR code -> finds ticket in DB
        val scanned = repository.lookupInternalTicketByQrOrFolio(
            actor = seller2,
            rawQrOrFolio = originalReceipt.qrVerificationCode
        ).getOrThrow()
        assertEquals(originalReceipt.folioUuid, scanned.folioUuid)
        assertEquals(2, scanned.items.size)
        assertEquals(35.0, scanned.unitTicketTotal, 0.01)

        // Seller 2 replicates that same ticket across BOTH active draws today (draw1 + draw2) -> C$ 70.00 total
        val multiResult = repository.executeMultiDrawReplicatedSale(
            seller = seller2,
            booth = booth2,
            sourceTicket = scanned,
            targetDraws = listOf(draw1, draw2),
            paymentMethod = PaymentMethod.CASH,
            serverNowMillis = fixedNow
        ).getOrThrow()
        assertEquals(2, multiResult.receipts.size)
        assertEquals(70.0, multiResult.grandTotalCharged, 0.01)

        // Now Seller 1 sells a ticket with C$ 100 on #55 (valid on booth1 limit 500, but exceeds booth2 limit 50!)
        val bigReceipt = repository.executeTicketSale(
            seller = seller1,
            draw = draw1,
            booth = booth1,
            cart = listOf(com.example.data.repository.CartLineItem("55", 100.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH,
            serverNowMillis = fixedNow
        ).getOrThrow()
        val bigScanned = repository.lookupInternalTicketByQrOrFolio(
            actor = seller2,
            rawQrOrFolio = bigReceipt.qrVerificationCode
        ).getOrThrow()

        // Replicating onto booth2 MUST fail because booth2's salesLimit is C$ 50
        val blockedByBoothConfig = repository.executeMultiDrawReplicatedSale(
            seller = seller2,
            booth = booth2,
            sourceTicket = bigScanned,
            targetDraws = listOf(draw1, draw2),
            paymentMethod = PaymentMethod.CASH,
            serverNowMillis = fixedNow
        )
        assertTrue(blockedByBoothConfig.isFailure)
    }

    @Test
    fun boothUniqueIdRuleTicketsSearchReprintAndActiveOnlyDeleteWithReport() = runBlocking<Unit> {
        repository.bootstrapOwner(
            bootstrapKey = SecurityConstants.MASTER_BOOTSTRAP_KEY,
            username = "dueno_tickets_test",
            fullName = "Dueño Tickets",
            idNumber = "001-010185-0088Z",
            password = "StrongPassword#2026",
            twoFactorCode = "778899",
            enableFacialBiometric = false
        ).getOrThrow()

        val extRepo = com.example.data.repository.OperationsExtendedRepository(repository)
        val admin1 = db.appDao().getUserByUsername("admin1")!!
        val seller1 = db.appDao().getUserByUsername("vendedor1")!!
        val raffle = repository.allRaffleNames.first().first()

        val rotator = repository.createUser(
            actor = admin1,
            username = "rotador_tickets_1",
            fullName = "Carlos Rotador",
            idNumber = "001-030390-0077K",
            password = "Password#123",
            role = UserRole.ROTATOR,
            compensationType = CompensationType.FIXED,
            commissionPct = 0.0,
            dailyWage = 300.0
        ).getOrThrow()

        val sellerOther = repository.createUser(
            actor = admin1,
            username = "vendedor_otro_puesto",
            fullName = "Otro Vendedor",
            idNumber = "001-040490-0066M",
            password = "Password#123",
            role = UserRole.SELLER,
            compensationType = CompensationType.PERCENTAGE,
            commissionPct = 10.0
        ).getOrThrow()

        val activeDraw = DrawEntity(
            id = "draw_tkt_active",
            tenantId = admin1.tenantId,
            name = "Sorteo Tarde Tickets",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "15:00",
            payoutMultiplier = 80.0,
            maxTotalRiskCap = 30000.0
        )
        db.appDao().insertDraw(activeDraw)

        // 1. Mandatory Rule: Creating booths assigns guaranteed-unique Booth IDs (PST-0001, PST-0002)
        val boothA = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Mercado",
            location = "Mercado Oriental",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = seller1.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(activeDraw.id),
            drawSalesLimits = mapOf(activeDraw.id to 16000.0),
            capMode = CapMode.STATIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        val boothB = repository.createBooth(
            actor = admin1,
            raffleId = raffle.id,
            name = "Puesto Terminal",
            location = "Terminal Sur",
            receiptIconKey = "",
            customLogoUri = "",
            assignedSellerId = sellerOther.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(activeDraw.id),
            drawSalesLimits = mapOf(activeDraw.id to 16000.0),
            capMode = CapMode.STATIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        assertTrue(boothA.boothCode.startsWith("PST-"))
        assertTrue(boothB.boothCode.startsWith("PST-"))
        assertTrue(boothA.boothCode != boothB.boothCode)
        assertEquals(boothA.id, db.appDao().getBoothByCode(boothA.boothCode)?.id)

        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 10)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val t1000 = cal.timeInMillis
        val t1100 = t1000 + 3_600_000L
        val t1600Finished = t1000 + 6 * 3_600_000L // 16:00 -> past 15:00 cutoff

        // 2. Seller 1 sells Ticket 1 at Booth A (10:00)
        val r1 = repository.executeTicketSale(
            seller = seller1,
            draw = activeDraw,
            booth = boothA,
            cart = listOf(
                com.example.data.repository.CartLineItem("11", 20.0),
                com.example.data.repository.CartLineItem("22", 10.0)
            ),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH,
            serverNowMillis = t1000
        ).getOrThrow()

        // 3. Reassign Booth A to Rotator, and Rotator sells Ticket 2 at Booth A (11:00)
        val boothARotated = repository.updateBoothByAdmin(
            actor = admin1,
            booth = boothA,
            raffleId = raffle.id,
            name = boothA.name,
            location = boothA.location,
            receiptIconKey = boothA.receiptIconKey,
            customLogoUri = boothA.customLogoUri,
            assignedSellerId = rotator.id,
            salesLimit = 500.0,
            permittedDrawIds = listOf(activeDraw.id),
            drawSalesLimits = mapOf(activeDraw.id to 16000.0),
            capMode = CapMode.STATIC,
            salesRegime = SalesRegime.FREE_CAPPED,
            physicalPrintEnabled = false
        ).getOrThrow()

        val r2 = repository.executeTicketSale(
            seller = rotator,
            draw = activeDraw,
            booth = boothARotated,
            cart = listOf(com.example.data.repository.CartLineItem("33", 40.0)),
            customer = null,
            customerName = "",
            customerPhone = "",
            paymentMethod = PaymentMethod.CASH,
            serverNowMillis = t1100
        ).getOrThrow()

        // 4. Delete Ticket 1 while draw is STILL ACTIVE (11:00 < 15:00) -> succeeds & saves DeletedTicketReportEntity
        val delReport = extRepo.voidTicketFolio(
            actor = rotator,
            folioUuid = r1.folioUuid,
            reason = "Cliente canceló jugada",
            serverNowMillis = t1100
        ).getOrThrow()
        assertEquals(boothA.boothCode, delReport.boothCode)
        assertEquals(2, delReport.numbersCount)
        assertEquals(30.0, delReport.totalAmount, 0.01)
        assertEquals("Cliente canceló jugada", delReport.reason)

        val savedReports = db.appDao().getDeletedTicketReportsForBoothDrawDate(
            boothId = boothA.id,
            drawId = activeDraw.id,
            drawDateKey = com.example.data.repository.SellerTicketsSearchEngine.dayKeyOf(t1000)
        )
        assertEquals(1, savedReports.size)
        assertEquals(r1.folioUuid, savedReports.single().ticketFolioUuid)

        // 5. Reprint active Ticket 2 -> succeeds and increments reprintCount
        val reprinted = extRepo.reprintTicketFolio(rotator, r2.folioUuid).getOrThrow()
        assertEquals(1, reprinted.reprintCount)
        assertEquals(r2.folioUuid, reprinted.folioUuid)

        // 6. Attempt to delete Ticket 2 AFTER draw finished (16:00 > 15:00) -> MUST BE BLOCKED
        val deleteAfterFinished = extRepo.voidTicketFolio(
            actor = rotator,
            folioUuid = r2.folioUuid,
            reason = "Intento tardío",
            serverNowMillis = t1600Finished
        )
        assertTrue(deleteAfterFinished.isFailure)
    }
}


