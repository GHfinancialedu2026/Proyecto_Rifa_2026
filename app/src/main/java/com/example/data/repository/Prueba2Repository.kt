package com.example.data.repository

import com.example.data.local.*
import com.example.security.CryptoVault
import com.example.security.SecurityConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.TimeZone
import java.util.UUID

data class CartLineItem(
    val number: String,
    val amount: Double
)

data class TicketReceiptResult(
    val folioUuid: String,
    val ticketIds: List<String>,
    val raffleName: String = "",
    val drawName: String,
    val boothName: String,
    val boothReceiptIconKey: String = BoothReceiptIcon.STORE.name,
    val boothCustomLogoUri: String = "",
    val boothIsExternal: Boolean = false,
    val boothExternalCompany: String = "",
    val sellerName: String,
    val customerCode: String = "",
    val customerDisplayName: String = "Venta Anónima",
    val items: List<CartLineItem>,
    val totalAmount: Double,
    val currency: CurrencyCode = CurrencyCode.NIO,
    val paymentMethod: PaymentMethod,
    val qrVerificationCode: String,
    val physicalPrinted: Boolean,
    val appliedPromotions: List<String>,
    val royaltyCode: String = "",
    val isLoyaltyFreeTicket: Boolean = false,
    val reprintCount: Int = 0,
    val timestamp: Long,
    val drawDateKey: String = "",
    val drawDateDisplay: String = ""
) {
    /**
     * Scannable QR payload that carries both the ticket verification code (`PR1-...`) and
     * each sold number's unique ID (`|N:15=NUM-XXXX-XXXX,...`) for physical tickets and QR winner payout.
     */
    val physicalQrPayload: String
        get() = TicketNumberIdCodec.buildQrPayload(
            qrCodeHash = qrVerificationCode,
            numberAndSaleIds = items.zip(ticketIds) { item, saleId -> item.number to saleId }
        )
}

class Prueba2Repository(
    val dao: AppDao,
    val prefs: PreferencesStore,
    val cryptoVault: CryptoVault
) {
    val ownerCount: Flow<Int> = dao.observeOwnerCount()
    val allTenants: Flow<List<TenantEntity>> = dao.observeAllTenants()
    val allRaffleNames: Flow<List<RaffleNameEntity>> = dao.observeAllRaffleNames()
    val allUsers: Flow<List<UserEntity>> = dao.observeAllUsers()
    val allDraws: Flow<List<DrawEntity>> = dao.observeAllDraws()
    val allNumberRules: Flow<List<NumberRuleEntity>> = dao.observeAllNumberRules()
    val allBooths: Flow<List<BoothEntity>> = dao.observeAllBooths()
    val allPromotions: Flow<List<PromotionEntity>> = dao.observeAllPromotions()
    val allCustomers: Flow<List<CustomerEntity>> = dao.observeAllCustomers()
    val allTickets: Flow<List<TicketSaleEntity>> = dao.observeAllTickets()
    val allHandovers: Flow<List<CashHandoverEntity>> = dao.observeAllHandovers()
    val allCashierExpenses: Flow<List<CashierExpenseEntity>> = dao.observeAllCashierExpenses()
    val allSupplies: Flow<List<SupplyInventoryEntity>> = dao.observeAllSupplies()
    val allSubstituteShifts: Flow<List<SubstituteShiftEntity>> = dao.observeAllSubstituteShifts()
    val allAttendanceLogs: Flow<List<AttendanceLogEntity>> = dao.observeAllAttendanceLogs()
    val allPerformanceEvals: Flow<List<PerformanceEvalEntity>> = dao.observeAllPerformanceEvals()
    val allPayrollReceipts: Flow<List<PayrollReceiptEntity>> = dao.observeAllPayrollReceipts()
    val allInternalLoans: Flow<List<InternalLoanEntity>> = dao.observeAllInternalLoans()
    val allFraudAlerts: Flow<List<FraudAnomalyAlertEntity>> = dao.observeAllFraudAlerts()
    val allMaintenanceLogs: Flow<List<SystemMaintenanceLogEntity>> = dao.observeAllMaintenanceLogs()
    val recentAuditLogs: Flow<List<AuditLogEntity>> = dao.observeRecentAuditLogs()
    val allFinishedDrawRecords: Flow<List<FinishedDrawRecordEntity>> = dao.observeAllFinishedDrawRecords()
    val allDailyDrawRegistry: Flow<List<DailyDrawRegistryEntity>> = dao.observeAllDailyDrawRegistry()
    val allAdminDrawNotifications: Flow<List<AdminDrawModificationNotificationEntity>> = dao.observeAllAdminDrawNotifications()
    val allDrawChangeHistory: Flow<List<DrawChangeHistoryEntity>> = dao.observeAllDrawChangeHistory()
    val allBoothChangeHistory: Flow<List<BoothChangeHistoryEntity>> = dao.observeAllBoothChangeHistory()
    val allDeletedTicketReports: Flow<List<DeletedTicketReportEntity>> = dao.observeAllDeletedTicketReports()
    val allWinningNumberSales: Flow<List<WinningNumberSaleEntity>> = dao.observeAllWinningNumberSales()
    val allExecutiveWinningDrawSummaries: Flow<List<ExecutiveWinningDrawSummaryEntity>> = dao.observeAllExecutiveWinningDrawSummaries()
    val systemPreferences: Flow<SystemPreferences> = prefs.preferencesFlow

    suspend fun markAdminDrawNotificationRead(notificationId: String) {
        dao.markAdminDrawNotificationRead(notificationId)
    }

    suspend fun markAllAdminDrawNotificationsRead(adminId: String) {
        dao.markAllAdminDrawNotificationsRead(adminId)
    }

    suspend fun recordAudit(
        actor: UserEntity?,
        tenantId: String,
        action: String,
        entityType: String,
        entityId: String,
        plainDetails: String
    ) {
        val enc = cryptoVault.encrypt(plainDetails)
        val ts = System.currentTimeMillis()
        val hash = SecurityConstants.sha256Hex("$tenantId|${actor?.id ?: "SYSTEM"}|$action|$entityType|$entityId|$ts|$plainDetails")
        dao.insertAuditLog(
            AuditLogEntity(
                tenantId = tenantId,
                actorUserId = actor?.id ?: "SYSTEM",
                actorName = actor?.fullName ?: "Sistema",
                actorRole = actor?.role ?: "SYSTEM",
                action = action,
                entityType = entityType,
                entityId = entityId,
                detailsEnc = enc,
                integrityHash = hash.take(16).uppercase(),
                createdAt = ts
            )
        )
    }

    // --- 1. First-Run Owner Setup Wizard ---
    suspend fun bootstrapOwner(
        bootstrapKey: String,
        username: String,
        fullName: String,
        idNumber: String,
        password: String,
        twoFactorCode: String,
        enableFacialBiometric: Boolean
    ): Result<UserEntity> {
        if (dao.getOwnerCount() > 0) {
            return Result.failure(IllegalStateException("El asistente inicial está bloqueado permanentemente."))
        }
        if (bootstrapKey.trim() != SecurityConstants.MASTER_BOOTSTRAP_KEY) {
            return Result.failure(IllegalArgumentException("Clave Maestra Bootstrap inválida."))
        }
        if (username.trim().length < 3 || fullName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("Ingrese usuario (mín. 3 caracteres) y nombre completo."))
        }
        if (idNumber.trim().length < 4) {
            return Result.failure(IllegalArgumentException("El número de cédula/identificación del Dueño es obligatorio (mín. 4 caracteres)."))
        }
        if (password.length < 8) {
            return Result.failure(IllegalArgumentException("La contraseña maestra debe tener al menos 8 caracteres."))
        }
        if (twoFactorCode.trim().length < 4) {
            return Result.failure(IllegalArgumentException("El código 2FA obligatorio debe tener al menos 4 dígitos."))
        }

        val salt = SecurityConstants.generateSalt()
        val hash = SecurityConstants.hashPassword(password, salt)

        // Internal Corporate Tenant
        dao.insertTenant(
            TenantEntity(
                tenantId = SecurityConstants.TENANT_INTERNAL,
                name = "Operación Corporativa Interna",
                isInternal = true,
                maxBooths = 999,
                isActive = true
            )
        )

        val owner = UserEntity(
            tenantId = SecurityConstants.TENANT_INTERNAL,
            username = username.trim(),
            fullName = fullName.trim(),
            idNumber = idNumber.trim(),
            role = UserRole.OWNER.name,
            passwordHash = hash,
            passwordSalt = salt,
            twoFactorCode = twoFactorCode.trim(),
            facialBiometricEnabled = enableFacialBiometric,
            isActive = true,
            isExternalRental = false,
            externalCompanyName = "",
            maxBoothQuota = 999
        )
        dao.insertUser(owner)

        // Initialize default draws, official Raffle Names catalog, default Administrators, and two default test Sellers
        ensureDefaultDatabaseSeeded(owner)

        recordAudit(
            actor = owner,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            action = "OWNER_BOOTSTRAP_COMPLETE",
            entityType = "USER",
            entityId = owner.id,
            plainDetails = "Cuenta maestra de Dueño inicializada (Cédula: ${owner.idNumber}) con PBKDF2+Salt y 2FA obligatorio. Catálogo oficial de rifas, administradores predeterminados y dos vendedores de prueba creados. Asistente inicial bloqueado."
        )
        return Result.success(owner)
    }

    /**
     * Idempotently initializes the database with:
     * 1. Internal corporate tenant, default daily draws, and official Raffle Names catalog.
     * 2. Pre-configured default Administrator accounts (admin1 Internal, admin2 External SaaS) with generic password 123456.
     * 3. Two pre-configured default test Seller accounts (vendedor1, vendedor2) linked by default via administrator_id
     *    to the initial Administrator account (admin1), both with generic password 123456.
     */
    suspend fun ensureDefaultDatabaseSeeded(owner: UserEntity? = null) {
        val existingTenants = dao.observeAllTenants().first()
        if (existingTenants.none { it.tenantId == SecurityConstants.TENANT_INTERNAL }) {
            dao.insertTenant(
                TenantEntity(
                    tenantId = SecurityConstants.TENANT_INTERNAL,
                    name = "Operación Corporativa Interna",
                    isInternal = true,
                    maxBooths = 999,
                    isActive = true
                )
            )
        }
        seedDefaultDrawsForTenant(SecurityConstants.TENANT_INTERNAL)
        seedDefaultRaffleNames(owner)

        val primaryRaffle = dao.getRaffleNameByName("La Diaria")
            ?: dao.observeAllRaffleNames().first().firstOrNull()
        val secondaryRaffle = dao.getRaffleNameByName("Rifa Nacional")
            ?: primaryRaffle

        // 1. Pre-Configured Default Administrator #1 (Internal — Initial Administrator Account)
        var initialAdmin = dao.getUserByUsername("admin1")
        if (initialAdmin == null) {
            val salt = SecurityConstants.generateSalt()
            val hash = SecurityConstants.hashPassword("123456", salt)
            initialAdmin = UserEntity(
                tenantId = SecurityConstants.TENANT_INTERNAL,
                username = "admin1",
                fullName = "Administrador Principal",
                idNumber = "001-100190-0001A",
                role = UserRole.ADMINISTRATOR.name,
                passwordHash = hash,
                passwordSalt = salt,
                twoFactorCode = "0000",
                facialBiometricEnabled = false,
                isActive = true,
                isOfflineMode = false,
                offlineActiveAllowed = true,
                isExternalRental = false,
                externalCompanyName = "",
                maxBoothQuota = 10,
                operationalExpensePct = 3.5,
                compensationType = CompensationType.PERCENTAGE.name,
                commissionPct = 8.0,
                dailyWage = 0.0,
                shift1Wage = 0.0,
                shift2Wage = 0.0,
                shift3Wage = 0.0,
                goalBonusAmount = 0.0,
                assignedRaffleId = primaryRaffle?.id ?: "",
                assignedRaffleName = primaryRaffle?.name ?: "",
                createdByUserId = owner?.id ?: "SYSTEM"
            )
            dao.insertUser(initialAdmin)
            recordAudit(
                actor = owner,
                tenantId = SecurityConstants.TENANT_INTERNAL,
                action = "DEFAULT_ADMIN_SEEDED",
                entityType = "USER",
                entityId = initialAdmin.id,
                plainDetails = "Administrador predeterminado @admin1 (Interno) inicializado con contraseña genérica (PBKDF2+Salt), Rifa=${initialAdmin.assignedRaffleName}, Cuota=${initialAdmin.maxBoothQuota}."
            )
        }

        // 2. Pre-Configured Default Administrator #2 (External / Rental SaaS Isolated Environment)
        if (dao.getUserByUsername("admin2") == null) {
            val extTenantId = "tenant_ext_default"
            if (dao.observeAllTenants().first().none { it.tenantId == extTenantId }) {
                dao.insertTenant(
                    TenantEntity(
                        tenantId = extTenantId,
                        name = "Renta Externa Demo",
                        isInternal = false,
                        maxBooths = 5,
                        isActive = true
                    )
                )
            }
            seedDefaultDrawsForTenant(extTenantId)
            val salt = SecurityConstants.generateSalt()
            val hash = SecurityConstants.hashPassword("123456", salt)
            val extAdmin = UserEntity(
                tenantId = extTenantId,
                username = "admin2",
                fullName = "Administrador Externo",
                idNumber = "001-200290-0002B",
                role = UserRole.ADMINISTRATOR.name,
                passwordHash = hash,
                passwordSalt = salt,
                twoFactorCode = "0000",
                facialBiometricEnabled = false,
                isActive = true,
                isOfflineMode = false,
                offlineActiveAllowed = true,
                isExternalRental = true,
                externalCompanyName = "Renta Externa Demo",
                maxBoothQuota = 5,
                operationalExpensePct = 3.0,
                compensationType = CompensationType.PERCENTAGE.name,
                commissionPct = 10.0,
                dailyWage = 0.0,
                shift1Wage = 0.0,
                shift2Wage = 0.0,
                shift3Wage = 0.0,
                goalBonusAmount = 0.0,
                assignedRaffleId = secondaryRaffle?.id ?: "",
                assignedRaffleName = secondaryRaffle?.name ?: "",
                createdByUserId = owner?.id ?: "SYSTEM"
            )
            dao.insertUser(extAdmin)
            recordAudit(
                actor = owner,
                tenantId = extTenantId,
                action = "DEFAULT_EXTERNAL_ADMIN_SEEDED",
                entityType = "USER",
                entityId = extAdmin.id,
                plainDetails = "Administrador predeterminado @admin2 (Externo / Renta SaaS) inicializado en entorno aislado con Rifa=${extAdmin.assignedRaffleName}."
            )
        }

        // 3. Two Pre-Configured Default Test Seller Accounts linked via administrator_id to initialAdmin (password 123456)
        if (dao.getUserByUsername("vendedor1") == null) {
            val salt = SecurityConstants.generateSalt()
            val hash = SecurityConstants.hashPassword("123456", salt)
            val seller1 = UserEntity(
                tenantId = initialAdmin.tenantId,
                username = "vendedor1",
                fullName = "Vendedor Prueba 1",
                idNumber = "001-150395-0011C",
                role = UserRole.SELLER.name,
                passwordHash = hash,
                passwordSalt = salt,
                twoFactorCode = "0000",
                facialBiometricEnabled = false,
                isActive = true,
                isOfflineMode = false,
                offlineActiveAllowed = true,
                isExternalRental = initialAdmin.isExternalRental,
                externalCompanyName = initialAdmin.externalCompanyName,
                compensationType = CompensationType.PERCENTAGE.name,
                commissionPct = 10.0,
                dailyWage = 0.0,
                shift1Wage = 0.0,
                shift2Wage = 0.0,
                shift3Wage = 0.0,
                goalBonusAmount = 0.0,
                administratorId = initialAdmin.id,
                assignedRaffleId = initialAdmin.assignedRaffleId,
                assignedRaffleName = initialAdmin.assignedRaffleName,
                createdByUserId = initialAdmin.id
            )
            dao.insertUser(seller1)
            recordAudit(
                actor = initialAdmin,
                tenantId = initialAdmin.tenantId,
                action = "DEFAULT_TEST_SELLER_SEEDED",
                entityType = "USER",
                entityId = seller1.id,
                plainDetails = "Vendedor de prueba predeterminado @vendedor1 (Comisión 10%) inicializado con contraseña genérica y vinculado por defecto vía administrator_id=${initialAdmin.id}."
            )
        }

        if (dao.getUserByUsername("vendedor2") == null) {
            val salt = SecurityConstants.generateSalt()
            val hash = SecurityConstants.hashPassword("123456", salt)
            val seller2 = UserEntity(
                tenantId = initialAdmin.tenantId,
                username = "vendedor2",
                fullName = "Vendedor Prueba 2",
                idNumber = "001-180496-0022D",
                role = UserRole.SELLER.name,
                passwordHash = hash,
                passwordSalt = salt,
                twoFactorCode = "0000",
                facialBiometricEnabled = false,
                isActive = true,
                isOfflineMode = false,
                offlineActiveAllowed = true,
                isExternalRental = initialAdmin.isExternalRental,
                externalCompanyName = initialAdmin.externalCompanyName,
                compensationType = CompensationType.FIXED.name,
                commissionPct = 0.0,
                dailyWage = 400.0,
                shift1Wage = 120.0,
                shift2Wage = 130.0,
                shift3Wage = 150.0,
                goalBonusAmount = 100.0,
                administratorId = initialAdmin.id,
                assignedRaffleId = initialAdmin.assignedRaffleId,
                assignedRaffleName = initialAdmin.assignedRaffleName,
                createdByUserId = initialAdmin.id
            )
            dao.insertUser(seller2)
            recordAudit(
                actor = initialAdmin,
                tenantId = initialAdmin.tenantId,
                action = "DEFAULT_TEST_SELLER_SEEDED",
                entityType = "USER",
                entityId = seller2.id,
                plainDetails = "Vendedor de prueba predeterminado @vendedor2 (Salario Fijo C$ 400/día) inicializado con contraseña genérica y vinculado por defecto vía administrator_id=${initialAdmin.id}."
            )
        }
    }

    private suspend fun seedDefaultRaffleNames(owner: UserEntity?) {
        val defaults = listOf("La Diaria", "Rifa Nacional", "Rifa Express")
        defaults.forEach { raffleTitle ->
            if (dao.getRaffleNameByName(raffleTitle) == null) {
                dao.insertRaffleName(
                    RaffleNameEntity(
                        name = raffleTitle,
                        createdByUserId = owner?.id ?: "SYSTEM",
                        createdByName = owner?.fullName ?: "Sistema"
                    )
                )
            }
        }
    }

    // --- Official Raffle Name Catalog Management (Management & Owner Add; Owner-Only 2FA Edit; Zero Deletion) ---
    suspend fun createRaffleName(actor: UserEntity, name: String): Result<RaffleNameEntity> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente Gerencia y el Dueño pueden agregar Nombres de Rifa oficiales al catálogo.")
            )
        }
        val cleanName = name.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Ingrese un Nombre de Rifa oficial válido (mín. 2 caracteres)."))
        }
        if (dao.getRaffleNameByName(cleanName) != null) {
            return Result.failure(IllegalArgumentException("El Nombre de Rifa '$cleanName' ya existe en el catálogo oficial."))
        }
        val entity = RaffleNameEntity(
            name = cleanName,
            createdByUserId = actor.id,
            createdByName = actor.fullName
        )
        dao.insertRaffleName(entity)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "RAFFLE_NAME_CREATED",
            entityType = "RAFFLE_NAME",
            entityId = entity.id,
            plainDetails = "Nombre de Rifa oficial '${entity.name}' agregado al catálogo por ${actor.fullName} (${actor.roleEnum.labelEs})."
        )
        return Result.success(entity)
    }

    suspend fun updateRaffleNameByOwner(
        actor: UserEntity,
        raffle: RaffleNameEntity,
        newName: String,
        twoFactorCode: String
    ): Result<RaffleNameEntity> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(
                IllegalStateException("Normativa: Gerencia solo puede agregar rifas. Únicamente el Dueño con 2FA obligatorio puede modificar Nombres de Rifa existentes. No se permite eliminar rifas.")
            )
        }
        if (twoFactorCode.trim() != actor.twoFactorCode) {
            return Result.failure(IllegalArgumentException("Código 2FA del Dueño inválido."))
        }
        val cleanName = newName.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Ingrese un Nombre de Rifa válido (mín. 2 caracteres)."))
        }
        val existingByName = dao.getRaffleNameByName(cleanName)
        if (existingByName != null && existingByName.id != raffle.id) {
            return Result.failure(IllegalArgumentException("Ya existe otra rifa oficial llamada '$cleanName'."))
        }
        val updated = raffle.copy(name = cleanName, updatedAt = System.currentTimeMillis())
        dao.updateRaffleName(updated)
        dao.propagateRaffleNameToUsers(updated.id, updated.name)
        dao.propagateRaffleNameToBooths(updated.id, updated.name)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "RAFFLE_NAME_MODIFIED_BY_OWNER_2FA",
            entityType = "RAFFLE_NAME",
            entityId = updated.id,
            plainDetails = "Dueño modificó Nombre de Rifa oficial '${raffle.name}' -> '${updated.name}' (2FA verificado) y sincronizó usuarios/puestos vinculados."
        )
        return Result.success(updated)
    }

    private suspend fun seedDefaultDrawsForTenant(tenantId: String) {
        if (dao.observeDrawsByTenant(tenantId).first().isNotEmpty()) return
        val defaults = listOf(
            DrawEntity(
                tenantId = tenantId,
                name = "Sorteo Mañana",
                colorHex = 0xFF0F6B7A,
                cutoffTime = "11:00",
                maxCapPerNumber = 0.0,
                payoutMultiplier = 80.0,
                greenThreshold = 150.0,
                amberThreshold = 320.0,
                redThreshold = 450.0,
                maxTotalRiskCap = 20000.0,
                isAutoBlocked = false,
                winningNumber = null,
                isClosed = false
            ),
            DrawEntity(
                tenantId = tenantId,
                name = "Sorteo Tarde",
                colorHex = 0xFFC9962B,
                cutoffTime = "15:00",
                maxCapPerNumber = 0.0,
                payoutMultiplier = 80.0,
                greenThreshold = 150.0,
                amberThreshold = 320.0,
                redThreshold = 450.0,
                maxTotalRiskCap = 20000.0,
                isAutoBlocked = false,
                winningNumber = null,
                isClosed = false
            ),
            DrawEntity(
                tenantId = tenantId,
                name = "Sorteo Noche",
                colorHex = 0xFF6B3FA0,
                cutoffTime = "23:30",
                maxCapPerNumber = 0.0,
                payoutMultiplier = 80.0,
                greenThreshold = 180.0,
                amberThreshold = 380.0,
                redThreshold = 520.0,
                maxTotalRiskCap = 25000.0,
                isAutoBlocked = false,
                winningNumber = null,
                isClosed = false
            )
        )
        defaults.forEach { dao.insertDraw(it) }
    }

    // --- 2. Authentication & Single-Device Offline Binding ---
    suspend fun authenticate(username: String, password: String): Result<UserEntity> {
        val user = dao.getUserByUsername(username.trim())
            ?: return Result.failure(IllegalArgumentException("Usuario o contraseña incorrectos."))

        if (!SecurityConstants.verifyPassword(password, user.passwordSalt, user.passwordHash)) {
            return Result.failure(IllegalArgumentException("Usuario o contraseña incorrectos."))
        }
        return validateUserAccess(user, "LOGIN_PASSWORD")
    }

    suspend fun authenticateBiometric(userId: String): Result<UserEntity> {
        val user = dao.getUserById(userId)
            ?: return Result.failure(IllegalArgumentException("Usuario no encontrado."))
        if (!user.facialBiometricEnabled) {
            return Result.failure(IllegalStateException("La autenticación biométrica facial no está habilitada para este usuario."))
        }
        return validateUserAccess(user, "LOGIN_FACIAL_BIOMETRIC")
    }

    private suspend fun validateUserAccess(user: UserEntity, method: String): Result<UserEntity> {
        if (!user.isActive) {
            return Result.failure(IllegalStateException("Acceso revocado/suspendido por Gerencia o Dueño."))
        }
        val tenants = allTenants.first()
        val tenant = tenants.firstOrNull { it.tenantId == user.tenantId }
        if (tenant != null && !tenant.isActive && user.roleEnum != UserRole.OWNER) {
            return Result.failure(IllegalStateException("El entorno externo (${tenant.name}) se encuentra suspendido."))
        }

        // Offline mode checks: strictly exclusive to Sellers & Rotators + Owner toggle + single-device binding
        var resolvedUser = user
        if (user.isOfflineMode) {
            if (!user.roleEnum.isStandardSeller) {
                return Result.failure(IllegalStateException("Normativa: El modo Offline es exclusivo para Vendedores y Rotadores/Suplentes. Los demás roles deben operar en línea."))
            }
            if (!user.offlineActiveAllowed) {
                return Result.failure(IllegalStateException("Usuario Offline INACTIVO por el Dueño. Acceso local denegado."))
            }
            val currentDeviceId = cryptoVault.getBoundDeviceId()
            if (user.boundDeviceId.isBlank()) {
                resolvedUser = user.copy(boundDeviceId = currentDeviceId)
                dao.updateUser(resolvedUser)
            } else if (user.boundDeviceId != currentDeviceId) {
                return Result.failure(IllegalStateException("Dispositivo no autorizado. Cuenta vinculada estrictamente a ${user.boundDeviceId}."))
            }
        }

        recordAudit(
            actor = resolvedUser,
            tenantId = resolvedUser.tenantId,
            action = method,
            entityType = "SESSION",
            entityId = resolvedUser.id,
            plainDetails = "Inicio de sesión exitoso (${resolvedUser.roleEnum.labelEs})${if (resolvedUser.isOfflineMode) " [Modo Offline]" else ""}"
        )
        return Result.success(resolvedUser)
    }

    // --- 3. User & Multi-Tenant Management ---
    suspend fun createUser(
        actor: UserEntity,
        username: String,
        fullName: String,
        idNumber: String,
        password: String,
        role: UserRole,
        isExternalRental: Boolean = false,
        externalTenantName: String = "",
        maxBoothQuota: Int = 5,
        operationalExpensePct: Double = 3.0,
        isOfflineMode: Boolean = false,
        compensationType: CompensationType = CompensationType.PERCENTAGE,
        commissionPct: Double = 10.0,
        dailyWage: Double = 0.0,
        shift1Wage: Double = 0.0,
        shift2Wage: Double = 0.0,
        shift3Wage: Double = 0.0,
        goalBonusAmount: Double = 0.0,
        facialBiometricEnabled: Boolean = false,
        assignedAdministratorId: String = "",
        assignedRaffleId: String = ""
    ): Result<UserEntity> {
        // Strict RBAC validation
        if (role == UserRole.OWNER) {
            return Result.failure(IllegalStateException("Solo puede existir la cuenta maestra del Dueño."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && role !in listOf(UserRole.SELLER, UserRole.ROTATOR)) {
            return Result.failure(IllegalStateException("Un Administrador solo puede crear cuentas de Vendedor o Rotador/Suplente."))
        }
        if (actor.roleEnum !in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.ADMINISTRATOR)) {
            return Result.failure(IllegalStateException("Su rol no tiene permisos para crear usuarios."))
        }
        if (isOfflineMode && !role.isStandardSeller) {
            return Result.failure(IllegalStateException("Normativa: El modo Offline está restringido exclusivamente a Vendedores y Rotadores/Suplentes."))
        }
        if (fullName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("El nombre completo del usuario es obligatorio."))
        }
        if (idNumber.trim().length < 4) {
            return Result.failure(IllegalArgumentException("El número de cédula/identificación es obligatorio (mín. 4 caracteres)."))
        }
        if (username.trim().length < 3 || password.length < 6) {
            return Result.failure(IllegalArgumentException("Usuario (mín. 3 chars) y contraseña (mín. 6 chars) son obligatorios."))
        }
        if (dao.getUserByUsername(username.trim()) != null) {
            return Result.failure(IllegalArgumentException("El nombre de usuario '${username.trim()}' ya existe."))
        }

        // Strict Mutual Exclusivity of Compensation Type Fields
        val effCommPct: Double
        val effS1: Double
        val effS2: Double
        val effS3: Double
        val effDaily: Double
        val effBonus: Double
        when (compensationType) {
            CompensationType.PERCENTAGE -> {
                if (commissionPct <= 0.0 || commissionPct > 50.0) {
                    return Result.failure(IllegalArgumentException("Tipo Comisión % seleccionado: ingrese un porcentaje válido mayor a 0% y hasta 50%."))
                }
                effCommPct = commissionPct
                effS1 = 0.0
                effS2 = 0.0
                effS3 = 0.0
                effDaily = 0.0
                effBonus = 0.0
            }
            CompensationType.FIXED -> {
                val cS1 = shift1Wage.coerceAtLeast(0.0)
                val cS2 = shift2Wage.coerceAtLeast(0.0)
                val cS3 = shift3Wage.coerceAtLeast(0.0)
                val sumShifts = cS1 + cS2 + cS3
                val resolvedDaily = if (sumShifts > 0.0) sumShifts else dailyWage.coerceAtLeast(0.0)
                if (resolvedDaily <= 0.0) {
                    return Result.failure(IllegalArgumentException("Tipo Salario Fijo seleccionado: ingrese un monto de salario diario/por sorteo mayor a C$ 0."))
                }
                effCommPct = 0.0
                effS1 = cS1
                effS2 = cS2
                effS3 = cS3
                effDaily = resolvedDaily
                effBonus = goalBonusAmount.coerceAtLeast(0.0)
            }
        }

        // Enforce 1:1 seller/booth quota parity for Administrators
        if (actor.roleEnum == UserRole.ADMINISTRATOR && role in listOf(UserRole.SELLER, UserRole.ROTATOR)) {
            val createdCount = dao.countSellersCreatedByAdmin(actor.id)
            if (createdCount >= actor.maxBoothQuota) {
                return Result.failure(
                    IllegalStateException("Cuota máxima alcanzada ($createdCount/${actor.maxBoothQuota} vendedores). Solicite ampliación a Gerencia o Dueño.")
                )
            }
        }

        // Automatic default Administrator ID binding for Sellers & Rotators
        val resolvedAdminId = when {
            actor.roleEnum == UserRole.ADMINISTRATOR && role.isStandardSeller -> actor.id
            role.isStandardSeller -> assignedAdministratorId.trim()
            else -> ""
        }
        val linkedAdmin = if (resolvedAdminId.isNotBlank()) dao.getUserById(resolvedAdminId) else null

        // Mandatory Raffle Assignment for Administrator Accounts & Inheritance to Downstream Hierarchy
        val resolvedRaffleId: String
        val resolvedRaffleName: String
        when {
            role == UserRole.ADMINISTRATOR -> {
                val raffle = if (assignedRaffleId.isNotBlank()) dao.getRaffleNameById(assignedRaffleId.trim()) else null
                if (raffle == null) {
                    return Result.failure(
                        IllegalArgumentException("Normativa: Al crear un Administrador es obligatorio seleccionar y asignar un Nombre de Rifa del catálogo oficial.")
                    )
                }
                resolvedRaffleId = raffle.id
                resolvedRaffleName = raffle.name
            }
            actor.roleEnum == UserRole.ADMINISTRATOR -> {
                resolvedRaffleId = actor.assignedRaffleId
                resolvedRaffleName = actor.assignedRaffleName
            }
            linkedAdmin != null -> {
                resolvedRaffleId = linkedAdmin.assignedRaffleId
                resolvedRaffleName = linkedAdmin.assignedRaffleName
            }
            else -> {
                resolvedRaffleId = ""
                resolvedRaffleName = ""
            }
        }

        // Determine Tenant Isolation & Inherited Internal/External Classification
        val targetTenantId: String
        val inheritedExternal: Boolean
        val inheritedCompanyName: String
        when {
            role == UserRole.ADMINISTRATOR && isExternalRental && actor.roleEnum.isExecutive -> {
                val newTenantId = "tenant_ext_${UUID.randomUUID().toString().take(8)}"
                val companyTitle = externalTenantName.trim().ifBlank { "Renta SaaS: ${fullName.trim()}" }
                dao.insertTenant(
                    TenantEntity(
                        tenantId = newTenantId,
                        name = companyTitle,
                        isInternal = false,
                        maxBooths = maxBoothQuota.coerceAtLeast(1),
                        isActive = true
                    )
                )
                seedDefaultDrawsForTenant(newTenantId)
                targetTenantId = newTenantId
                inheritedExternal = true
                inheritedCompanyName = companyTitle
            }
            actor.roleEnum == UserRole.ADMINISTRATOR -> {
                // Automatic inheritance from creating Administrator (Internal or External)
                targetTenantId = actor.tenantId
                inheritedExternal = actor.isExternalRental
                inheritedCompanyName = actor.externalCompanyName
            }
            linkedAdmin != null -> {
                // Automatic inheritance from assigned Administrator (when created by Management/Owner)
                targetTenantId = linkedAdmin.tenantId
                inheritedExternal = linkedAdmin.isExternalRental
                inheritedCompanyName = linkedAdmin.externalCompanyName
            }
            else -> {
                targetTenantId = actor.tenantId
                inheritedExternal = false
                inheritedCompanyName = ""
            }
        }

        val salt = SecurityConstants.generateSalt()
        val hash = SecurityConstants.hashPassword(password, salt)
        val effectiveOffline = isOfflineMode && role.isStandardSeller
        val deviceId = if (effectiveOffline) cryptoVault.getBoundDeviceId() else ""

        val newUser = UserEntity(
            tenantId = targetTenantId,
            username = username.trim(),
            fullName = fullName.trim(),
            idNumber = idNumber.trim(),
            role = role.name,
            passwordHash = hash,
            passwordSalt = salt,
            twoFactorCode = "0000",
            facialBiometricEnabled = facialBiometricEnabled,
            isActive = true,
            isOfflineMode = effectiveOffline,
            offlineActiveAllowed = true,
            boundDeviceId = deviceId,
            isExternalRental = inheritedExternal,
            externalCompanyName = inheritedCompanyName,
            maxBoothQuota = maxBoothQuota.coerceAtLeast(1),
            operationalExpensePct = operationalExpensePct.coerceIn(0.0, 50.0),
            compensationType = compensationType.name,
            commissionPct = effCommPct,
            dailyWage = effDaily,
            shift1Wage = effS1,
            shift2Wage = effS2,
            shift3Wage = effS3,
            goalBonusAmount = effBonus,
            administratorId = resolvedAdminId,
            assignedRaffleId = resolvedRaffleId,
            assignedRaffleName = resolvedRaffleName,
            createdByUserId = actor.id
        )
        dao.insertUser(newUser)

        recordAudit(
            actor = actor,
            tenantId = targetTenantId,
            action = "USER_CREATED",
            entityType = "USER",
            entityId = newUser.id,
            plainDetails = "Usuario ${newUser.username} (${role.labelEs}) creado. Cédula=${newUser.idNumber}, Pago=${compensationType.labelEs} (Com=${effCommPct}%, Fijo=C$ $effDaily), Rifa=${resolvedRaffleName.ifBlank { "N/A" }}, Clasificación=${if (inheritedExternal) "EXTERNO ($inheritedCompanyName)" else "INTERNO"}, Cuota=$maxBoothQuota, Offline=$effectiveOffline, VinculaciónPorDefecto administrator_id=${resolvedAdminId.ifBlank { "N/A" }}"
        )
        return Result.success(newUser)
    }

    /**
     * Owner-Exclusive User Modification with Mandatory 2FA.
     * Management (Gerencia) is strictly limited to creating and viewing user accounts.
     */
    suspend fun updateUserByOwner(
        actor: UserEntity,
        target: UserEntity,
        fullName: String,
        idNumber: String,
        role: UserRole,
        compensationType: CompensationType,
        commissionPct: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        newPassword: String,
        facialBiometricEnabled: Boolean,
        assignedRaffleId: String = target.assignedRaffleId,
        twoFactorCode: String
    ): Result<UserEntity> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(
                IllegalStateException("Normativa: Gerencia solo puede crear y visualizar usuarios. Únicamente el Dueño con 2FA obligatorio puede modificar información de usuarios.")
            )
        }
        if (twoFactorCode.trim() != actor.twoFactorCode) {
            return Result.failure(IllegalArgumentException("Código 2FA del Dueño inválido."))
        }
        if (fullName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("El nombre completo es obligatorio."))
        }
        if (idNumber.trim().length < 4) {
            return Result.failure(IllegalArgumentException("El número de cédula/identificación es obligatorio (mín. 4 caracteres)."))
        }
        if (newPassword.isNotBlank() && newPassword.length < 6) {
            return Result.failure(IllegalArgumentException("La nueva contraseña debe tener al menos 6 caracteres."))
        }

        val resolvedRole = if (target.roleEnum == UserRole.OWNER) {
            UserRole.OWNER
        } else if (role == UserRole.OWNER) {
            return Result.failure(IllegalStateException("No se puede asignar el rol Dueño a otra cuenta."))
        } else {
            role
        }

        // Strict Mutual Exclusivity of Compensation Type Fields
        val effCommPct: Double
        val effS1: Double
        val effS2: Double
        val effS3: Double
        val effDaily: Double
        val effBonus: Double
        when (compensationType) {
            CompensationType.PERCENTAGE -> {
                if (commissionPct <= 0.0 || commissionPct > 50.0) {
                    return Result.failure(IllegalArgumentException("Tipo Comisión % seleccionado: ingrese un porcentaje válido mayor a 0% y hasta 50%."))
                }
                effCommPct = commissionPct
                effS1 = 0.0
                effS2 = 0.0
                effS3 = 0.0
                effDaily = 0.0
                effBonus = 0.0
            }
            CompensationType.FIXED -> {
                val cS1 = shift1Wage.coerceAtLeast(0.0)
                val cS2 = shift2Wage.coerceAtLeast(0.0)
                val cS3 = shift3Wage.coerceAtLeast(0.0)
                val sumShifts = cS1 + cS2 + cS3
                if (sumShifts <= 0.0) {
                    return Result.failure(IllegalArgumentException("Tipo Salario Fijo seleccionado: ingrese al menos un sorteo con monto mayor a C$ 0."))
                }
                effCommPct = 0.0
                effS1 = cS1
                effS2 = cS2
                effS3 = cS3
                effDaily = sumShifts
                effBonus = goalBonusAmount.coerceAtLeast(0.0)
            }
        }

        // Mandatory Raffle Assignment when target role is ADMINISTRATOR
        val nextRaffleId: String
        val nextRaffleName: String
        if (resolvedRole == UserRole.ADMINISTRATOR) {
            val raffle = if (assignedRaffleId.isNotBlank()) dao.getRaffleNameById(assignedRaffleId.trim()) else null
            if (raffle == null) {
                return Result.failure(IllegalArgumentException("Normativa: Todo Administrador debe tener asignado un Nombre de Rifa del catálogo oficial."))
            }
            nextRaffleId = raffle.id
            nextRaffleName = raffle.name
        } else {
            nextRaffleId = target.assignedRaffleId
            nextRaffleName = target.assignedRaffleName
        }

        val nextSalt: String
        val nextHash: String
        if (newPassword.isNotBlank()) {
            nextSalt = SecurityConstants.generateSalt()
            nextHash = SecurityConstants.hashPassword(newPassword, nextSalt)
        } else {
            nextSalt = target.passwordSalt
            nextHash = target.passwordHash
        }

        val updated = target.copy(
            fullName = fullName.trim(),
            idNumber = idNumber.trim(),
            role = resolvedRole.name,
            compensationType = compensationType.name,
            commissionPct = effCommPct,
            dailyWage = effDaily,
            shift1Wage = effS1,
            shift2Wage = effS2,
            shift3Wage = effS3,
            goalBonusAmount = effBonus,
            assignedRaffleId = nextRaffleId,
            assignedRaffleName = nextRaffleName,
            passwordSalt = nextSalt,
            passwordHash = nextHash,
            facialBiometricEnabled = facialBiometricEnabled
        )
        dao.updateUser(updated)
        recordAudit(
            actor = actor,
            tenantId = target.tenantId,
            action = "USER_MODIFIED_BY_OWNER_2FA",
            entityType = "USER",
            entityId = target.id,
            plainDetails = "Dueño modificó usuario @${target.username} (2FA verificado): Nombre '${target.fullName}'->'${updated.fullName}', Cédula '${target.idNumber}'->'${updated.idNumber}', Rol ${target.role}->${updated.role}, Pago=${compensationType.labelEs} (Com=${effCommPct}%, Fijo=C$ $effDaily), Rifa=${nextRaffleName.ifBlank { "N/A" }}, PasswordActualizada=${newPassword.isNotBlank()}"
        )
        return Result.success(updated)
    }

    suspend fun toggleUserAccess(actor: UserEntity, target: UserEntity, active: Boolean): Result<Unit> {
        if (target.roleEnum == UserRole.OWNER) {
            return Result.failure(IllegalStateException("No se puede suspender al Dueño."))
        }
        if (actor.roleEnum !in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.ADMINISTRATOR)) {
            return Result.failure(IllegalStateException("Sin permisos para suspender/habilitar usuarios."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR) {
            val isOwnedSeller = target.roleEnum.isStandardSeller &&
                (target.administratorId == actor.id || target.createdByUserId == actor.id)
            if (!isOwnedSeller) {
                return Result.failure(IllegalStateException("Normativa: Un Administrador solo puede gestionar los Vendedores o Rotadores creados bajo su propio ID."))
            }
        }
        dao.updateUser(target.copy(isActive = active))
        recordAudit(
            actor = actor,
            tenantId = target.tenantId,
            action = if (active) "USER_ENABLED" else "USER_ACCESS_REVOKED",
            entityType = "USER",
            entityId = target.id,
            plainDetails = "Acceso de ${target.username} cambiado a activo=$active"
        )
        return Result.success(Unit)
    }

    suspend fun updateAdminQuotaAndExpense(
        actor: UserEntity,
        admin: UserEntity,
        newQuota: Int,
        newExpensePct: Double
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo Gerencia o Dueño pueden ajustar cuotas de Administradores."))
        }
        dao.updateUser(admin.copy(maxBoothQuota = newQuota.coerceAtLeast(1), operationalExpensePct = newExpensePct.coerceIn(0.0, 50.0)))
        recordAudit(
            actor = actor,
            tenantId = admin.tenantId,
            action = "ADMIN_QUOTA_UPDATED",
            entityType = "USER",
            entityId = admin.id,
            plainDetails = "Admin ${admin.username}: cuota ${admin.maxBoothQuota} -> $newQuota, % deducible ${admin.operationalExpensePct}% -> $newExpensePct%"
        )
        return Result.success(Unit)
    }

    suspend fun toggleOfflineUserStatusByOwner(
        actor: UserEntity,
        target: UserEntity,
        offlineAllowed: Boolean,
        twoFactorCode: String
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(IllegalStateException("Solo el Dueño puede alternar el estado Activo/Inactivo de usuarios Offline."))
        }
        if (twoFactorCode.trim() != actor.twoFactorCode) {
            return Result.failure(IllegalArgumentException("Código 2FA del Dueño inválido."))
        }
        dao.updateUser(target.copy(offlineActiveAllowed = offlineAllowed))
        recordAudit(
            actor = actor,
            tenantId = target.tenantId,
            action = "OFFLINE_USER_STATUS_TOGGLED",
            entityType = "USER",
            entityId = target.id,
            plainDetails = "Estado Offline de ${target.username} establecido en ${if (offlineAllowed) "ACTIVO" else "INACTIVO"} (2FA verificado)"
        )
        return Result.success(Unit)
    }

    suspend fun deleteUserPermanentlyByOwner(
        actor: UserEntity,
        target: UserEntity,
        twoFactorCode: String
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(IllegalStateException("Prohibido: Solo el Dueño puede eliminar usuarios permanentemente."))
        }
        if (target.roleEnum == UserRole.OWNER) {
            return Result.failure(IllegalStateException("No se puede eliminar la cuenta maestra del Dueño."))
        }
        if (twoFactorCode.trim() != actor.twoFactorCode) {
            return Result.failure(IllegalArgumentException("Código 2FA del Dueño inválido."))
        }
        dao.deleteUserById(target.id)
        recordAudit(
            actor = actor,
            tenantId = target.tenantId,
            action = "USER_DELETED_PERMANENT",
            entityType = "USER",
            entityId = target.id,
            plainDetails = "Usuario ${target.username} (${target.role}) eliminado definitivamente por Dueño con 2FA."
        )
        return Result.success(Unit)
    }

    suspend fun toggleTenantStatus(
        actor: UserEntity,
        tenantId: String,
        active: Boolean
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo Gerencia o Dueño pueden suspender o reactivar entornos SaaS externos."))
        }
        if (tenantId == SecurityConstants.TENANT_INTERNAL) {
            return Result.failure(IllegalStateException("No se puede suspender el entorno operativo interno principal."))
        }
        dao.updateTenantStatus(tenantId, active)
        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = if (active) "EXTERNAL_TENANT_REACTIVATED" else "EXTERNAL_TENANT_SUSPENDED",
            entityType = "TENANT",
            entityId = tenantId,
            plainDetails = "Entorno SaaS Externo ($tenantId) ${if (active) "REACTIVADO" else "SUSPENDIDO"} por ${actor.fullName} (${actor.roleEnum.labelEs})."
        )
        return Result.success(Unit)
    }

    private fun canActorManageDraws(actor: UserEntity): Boolean =
        actor.roleEnum.isExecutive || (actor.roleEnum == UserRole.ADMINISTRATOR && actor.isExternalRental)

    // --- 4. Consolidated Draw Management & Optical 00-99 Risk Controls ---
    suspend fun saveDraw(
        actor: UserEntity,
        existingId: String?,
        name: String,
        colorHex: Long,
        cutoffTime: String,
        payoutMultiplier: Double,
        maxTotalRiskCap: Double,
        serverNowMillis: Long = System.currentTimeMillis(),
        targetDateKey: String = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
    ): Result<Unit> {
        if (!canActorManageDraws(actor)) {
            return Result.failure(
                IllegalStateException(
                    "Normativa: Los Administradores Internos no tienen acceso al Panel de Gestión de Sorteos. Solo Gerencia, Dueño y Administradores Externos (en su base aislada) pueden gestionar sorteos."
                )
            )
        }
        val existingDraw = existingId?.let { dao.getDrawById(it) }
        if (existingDraw != null) {
            if (actor.roleEnum == UserRole.MANAGEMENT) {
                return Result.failure(
                    IllegalStateException(
                        "Regla general: El Gerente únicamente puede agregar y ver sorteos. Solo el Dueño puede modificar sorteos."
                    )
                )
            }
            if (actor.roleEnum == UserRole.OWNER) {
                val todayEntry = dao.getDailyDrawRegistryByTenant(existingDraw.tenantId)
                    .firstOrNull { it.id == DailyDrawRegistryBuilder.entryIdFor(existingDraw.id, targetDateKey) }
                if (!DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                        draw = existingDraw,
                        serverNowMillis = serverNowMillis,
                        targetDateKey = targetDateKey,
                        todayRegistryEntry = todayEntry
                    )
                ) {
                    return Result.failure(
                        IllegalStateException(
                            "Regla general: Solo el Dueño puede modificar la información o el límite máximo de riesgo y pérdida de un sorteo mientras el sorteo esté ACTIVO y corresponda a la fecha actual."
                        )
                    )
                }
            }
            if (actor.roleEnum == UserRole.ADMINISTRATOR && existingDraw.tenantId != actor.tenantId) {
                return Result.failure(IllegalStateException("Aislamiento Multi-Tenant: Solo puede modificar sorteos dentro de su entorno externo."))
            }
        }
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre único del sorteo es obligatorio."))
        }
        val rawCutoff = cutoffTime.trim().ifBlank { "18:00" }
        val cleanCutoff = DailyDrawRegistryBuilder.normalizeCutoffTime(rawCutoff)
            ?: return Result.failure(IllegalArgumentException("Ingrese una hora de finalización válida en formato HH:mm (ej. 19:00)."))

        // Rule 2: Strict uniqueness for draw name (case-insensitive), assigned visual color, AND cutoff/finalization time
        val tenantDraws = dao.observeDrawsByTenant(actor.tenantId).first()
        val otherDraws = tenantDraws.filter { it.id != existingId }
        if (otherDraws.any { it.name.trim().equals(cleanName, ignoreCase = true) }) {
            return Result.failure(
                IllegalArgumentException("Nombre duplicado: Ya existe un sorteo llamado '$cleanName'. Cada sorteo debe tener un nombre único e irrepetible.")
            )
        }
        val conflictingCutoffDraw = DailyDrawRegistryBuilder.findDrawWithSameCutoffTime(
            cutoffTime = cleanCutoff,
            existingDraws = tenantDraws,
            excludeDrawId = existingId
        )
        if (conflictingCutoffDraw != null) {
            return Result.failure(
                IllegalArgumentException(
                    "Normativa: No se puede crear ni guardar el sorteo porque la hora de finalización ($cleanCutoff) ya existe declarada en el sorteo '${conflictingCutoffDraw.name}'. Cada sorteo debe tener una hora de finalización única."
                )
            )
        }
        if (otherDraws.any { it.colorHex == colorHex }) {
            return Result.failure(
                IllegalArgumentException("Color duplicado: El color seleccionado ya está asignado a otro sorteo. Seleccione un color visual único.")
            )
        }

        val safeMult = payoutMultiplier.coerceIn(10.0, 1000.0)
        val safeMaxRisk = maxTotalRiskCap.coerceAtLeast(500.0)
        val impliedScale = (safeMaxRisk / safeMult).coerceAtLeast(30.0)

        // Rule 1: No per-number cap on daily draws — governed exclusively by Max Total Risk Limit
        val draw = if (existingDraw != null) {
            existingDraw.copy(
                name = cleanName,
                colorHex = colorHex,
                cutoffTime = cleanCutoff,
                maxCapPerNumber = 0.0,
                payoutMultiplier = safeMult,
                maxTotalRiskCap = safeMaxRisk
            )
        } else {
            // Initial state of every draw created by Owner or Management is strictly ACTIVO
            DrawEntity(
                id = UUID.randomUUID().toString(),
                tenantId = actor.tenantId,
                name = cleanName,
                colorHex = colorHex,
                cutoffTime = cleanCutoff,
                maxCapPerNumber = 0.0,
                payoutMultiplier = safeMult,
                greenThreshold = (impliedScale * 0.35).coerceAtLeast(10.0),
                amberThreshold = (impliedScale * 0.65).coerceAtLeast(20.0),
                redThreshold = (impliedScale * 0.85).coerceAtLeast(30.0),
                maxTotalRiskCap = safeMaxRisk,
                isAutoBlocked = false,
                winningNumber = null,
                isClosed = false
            )
        }
        dao.insertDraw(draw)
        val changeTs = System.currentTimeMillis()
        dao.insertDrawChangeHistory(
            DrawChangeHistoryEntity(
                tenantId = draw.tenantId,
                drawId = draw.id,
                actionType = if (existingDraw == null) "CREADO" else "MODIFICADO",
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                drawName = draw.name,
                colorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = draw.payoutMultiplier,
                maxTotalRiskCap = draw.maxTotalRiskCap,
                maxRestrictedPerBuyer = draw.maxRestrictedPerBuyer,
                previousDrawName = existingDraw?.name,
                previousCutoffTime = existingDraw?.cutoffTime,
                previousPayoutMultiplier = existingDraw?.payoutMultiplier,
                previousMaxTotalRiskCap = existingDraw?.maxTotalRiskCap,
                previousMaxRestrictedPerBuyer = existingDraw?.maxRestrictedPerBuyer,
                previousColorHex = existingDraw?.colorHex,
                createdAt = changeTs
            )
        )
        if (actor.roleEnum.isExecutive) {
            syncDailyDrawRegistry(
                serverNowMillis = changeTs,
                tenantId = draw.tenantId,
                actor = actor
            )
        }
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = if (existingDraw == null) "DRAW_CREATED" else "DRAW_UPDATED",
            entityType = "DRAW",
            entityId = draw.id,
            plainDetails = "Sorteo '${draw.name}' cierre ${draw.cutoffTime}, Límite Máx Riesgo Total C$ ${"%.2f".format(draw.maxTotalRiskCap)}, pago ${draw.payoutMultiplier.toInt()}x, color #${colorHex.toString(16).uppercase()}"
        )
        return Result.success(Unit)
    }

    suspend fun deleteDraw(actor: UserEntity, draw: DrawEntity): Result<Unit> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(
                IllegalStateException(
                    "Normativa: Únicamente el Dueño tiene facultad exclusiva para eliminar un sorteo."
                )
            )
        }
        val allTickets = dao.observeAllTickets().first()
        val allFinishedRecords = dao.observeAllFinishedDrawRecords().first()
        val allUsers = dao.observeAllUsers().first()
        val deletionCheck = DailyDrawRegistryBuilder.checkDrawDeletionEligibility(
            drawId = draw.id,
            allTickets = allTickets,
            allFinishedRecords = allFinishedRecords,
            allUsers = allUsers
        )
        if (!deletionCheck.canDelete) {
            val summary = deletionCheck.buildDenialSummaryEs()
            recordAudit(
                actor = actor,
                tenantId = draw.tenantId,
                action = "DRAW_DELETE_DENIED",
                entityType = "DRAW",
                entityId = draw.id,
                plainDetails = "Eliminación denegada del sorteo '${draw.name}' (cierre ${draw.cutoffTime}): existen $summary asignados a este sorteo."
            )
            return Result.failure(
                IllegalStateException(
                    "Eliminación denegada: el sorteo '${draw.name}' tiene $summary asignados. Solo se puede eliminar un sorteo sin registros de ventas."
                )
            )
        }
        dao.deleteNumberRulesByDraw(draw.id)
        dao.deleteDailyDrawRegistryByDraw(draw.id)
        dao.deleteDrawById(draw.id)
        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "DRAW_DELETED",
            entityType = "DRAW",
            entityId = draw.id,
            plainDetails = "Sorteo '${draw.name}' (cierre ${draw.cutoffTime}) eliminado por ${actor.fullName} (${actor.roleEnum.labelEs}). Verificado sin registros de ventas de vendedores ni rotadores (internos/externos)."
        )
        return Result.success(Unit)
    }

    suspend fun updateNumberRule(
        actor: UserEntity,
        draw: DrawEntity,
        number: String,
        isRestricted: Boolean,
        customCap: Double?
    ): Result<Unit> {
        if (!canActorManageDraws(actor)) {
            return Result.failure(
                IllegalStateException("Normativa: Los Administradores Internos no pueden modificar restricciones de sorteos internos. Exclusivo de Gerencia, Dueño o Administradores Externos.")
            )
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && draw.tenantId != actor.tenantId) {
            return Result.failure(IllegalStateException("Aislamiento Multi-Tenant: Acceso denegado a sorteos externos."))
        }
        val cleanCap = customCap?.takeIf { it > 0.0 }
        dao.upsertNumberRule(
            NumberRuleEntity(
                drawId = draw.id,
                tenantId = draw.tenantId,
                number = number.padStart(2, '0'),
                isRestricted = isRestricted,
                customCap = cleanCap
            )
        )
        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "NUMBER_RULE_UPDATED",
            entityType = "NUMBER_RULE",
            entityId = "${draw.id}_$number",
            plainDetails = "Sorteo ${draw.name} Nº $number -> Restringido=$isRestricted, Tope Opcional=${cleanCap?.let { "C$ ${"%.2f".format(it)}" } ?: "Solo Riesgo Global"}"
        )
        return Result.success(Unit)
    }

    suspend fun updateDrawRiskThresholds(
        actor: UserEntity,
        draw: DrawEntity,
        green: Double,
        amber: Double,
        red: Double,
        maxTotalRiskCap: Double,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo Gerencia y Dueño pueden configurar umbrales de riesgo."))
        }
        val targetMaxRisk = maxTotalRiskCap.coerceAtLeast(500.0)
        val isChangingMaxRiskCap = kotlin.math.abs(targetMaxRisk - draw.maxTotalRiskCap) > 0.001
        if (isChangingMaxRiskCap) {
            if (actor.roleEnum != UserRole.OWNER) {
                return Result.failure(
                    IllegalStateException(
                        "Regla general: Únicamente el Dueño puede modificar el límite máximo de riesgo y pérdida de un sorteo."
                    )
                )
            }
            val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
            val todayEntry = dao.getDailyDrawRegistryByTenant(draw.tenantId)
                .firstOrNull { it.id == DailyDrawRegistryBuilder.entryIdFor(draw.id, todayKey) }
            if (!DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                    draw = draw,
                    serverNowMillis = serverNowMillis,
                    targetDateKey = todayKey,
                    todayRegistryEntry = todayEntry
                )
            ) {
                return Result.failure(
                    IllegalStateException(
                        "Regla general: Solo el Dueño puede modificar el límite máximo de riesgo y pérdida mientras el sorteo esté ACTIVO en la fecha actual."
                    )
                )
            }
        }
        val updated = draw.copy(
            greenThreshold = green.coerceAtLeast(1.0),
            amberThreshold = amber.coerceAtLeast(green + 1.0),
            redThreshold = red.coerceAtLeast(amber + 1.0),
            maxTotalRiskCap = if (isChangingMaxRiskCap) targetMaxRisk else draw.maxTotalRiskCap
        )
        dao.updateDraw(updated)
        if (isChangingMaxRiskCap) {
            val changeTs = System.currentTimeMillis()
            dao.insertDrawChangeHistory(
                DrawChangeHistoryEntity(
                    tenantId = updated.tenantId,
                    drawId = updated.id,
                    actionType = "MODIFICADO",
                    actorUserId = actor.id,
                    actorName = actor.fullName,
                    actorRole = actor.roleEnum.labelEs,
                    drawName = updated.name,
                    colorHex = updated.colorHex,
                    cutoffTime = updated.cutoffTime,
                    payoutMultiplier = updated.payoutMultiplier,
                    maxTotalRiskCap = updated.maxTotalRiskCap,
                    maxRestrictedPerBuyer = updated.maxRestrictedPerBuyer,
                    previousDrawName = draw.name,
                    previousCutoffTime = draw.cutoffTime,
                    previousPayoutMultiplier = draw.payoutMultiplier,
                    previousMaxTotalRiskCap = draw.maxTotalRiskCap,
                    previousMaxRestrictedPerBuyer = draw.maxRestrictedPerBuyer,
                    previousColorHex = draw.colorHex,
                    createdAt = changeTs
                )
            )
            syncDailyDrawRegistry(
                serverNowMillis = serverNowMillis,
                tenantId = updated.tenantId,
                actor = actor
            )
        }
        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "RISK_THRESHOLDS_UPDATED",
            entityType = "DRAW",
            entityId = draw.id,
            plainDetails = "Umbrales ${draw.name}: Verde<=C$ $green, Ámbar<=C$ $amber, Rojo>=C$ $red, Límite Riesgo Total=C$ ${updated.maxTotalRiskCap}"
        )
        return Result.success(Unit)
    }

    suspend fun overrideDrawRiskBlockByOwner(
        actor: UserEntity,
        draw: DrawEntity,
        newMaxRiskCap: Double,
        twoFactorCode: String
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(IllegalStateException("Solo el Dueño con 2FA puede levantar un bloqueo por Límite Máximo de Riesgo."))
        }
        if (twoFactorCode.trim() != actor.twoFactorCode) {
            return Result.failure(IllegalArgumentException("Código 2FA del Dueño inválido."))
        }
        dao.updateDraw(draw.copy(isAutoBlocked = false, maxTotalRiskCap = newMaxRiskCap.coerceAtLeast(draw.maxTotalRiskCap)))
        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "OWNER_RISK_BLOCK_OVERRIDE",
            entityType = "DRAW",
            entityId = draw.id,
            plainDetails = "Bloqueo automático levantado con 2FA por Dueño. Nuevo límite riesgo total: C$ ${"%.2f".format(newMaxRiskCap)}"
        )
        return Result.success(Unit)
    }

    suspend fun declareWinningNumber(
        actor: UserEntity,
        draw: DrawEntity,
        winningNumber: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<Int> {
        if (!canActorManageDraws(actor)) {
            return Result.failure(
                IllegalStateException(
                    "Normativa: Los Administradores Internos no pueden declarar números ganadores. Esta facultad pertenece exclusivamente a Gerencia, Dueño o Administradores Externos en su entorno aislado."
                )
            )
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && draw.tenantId != actor.tenantId) {
            return Result.failure(IllegalStateException("Aislamiento Multi-Tenant: Solo puede declarar ganadores de su propio entorno externo."))
        }
        if (draw.winningNumber != null) {
            return Result.failure(IllegalStateException("El sorteo '${draw.name}' ya tiene número ganador oficial declarado (${draw.winningNumber})."))
        }
        // Rule 4: Strict Post-Cutoff Winning Number Declaration Guard
        if (RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis)) {
            recordAudit(
                actor = actor,
                tenantId = draw.tenantId,
                action = "WINNING_NUMBER_BLOCKED_ACTIVE_DRAW",
                entityType = "DRAW",
                entityId = draw.id,
                plainDetails = "Intento bloqueado de declarar número ganador en '${draw.name}' mientras sigue activo o antes de pasar su hora límite (${draw.cutoffTime})."
            )
            return Result.failure(
                IllegalStateException("Prohibido: No puede declarar un número ganador mientras '${draw.name}' siga activo o antes de pasar su hora límite de cierre (${draw.cutoffTime}).")
            )
        }
        val cleanNum = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        val updatedDraw = draw.copy(winningNumber = cleanNum, isClosed = true)
        dao.updateDraw(updatedDraw)

        // P0 Automatic Release on Win: A restricted number automatically loses restriction across subsequent draws once it wins!
        dao.unrestrictNumberAcrossTenant(draw.tenantId, cleanNum)

        // Accounting Segregation: Move Active Transit tickets of this closed draw to Pending Accounts Receivable
        dao.transitionTicketsShiftState(
            drawId = draw.id,
            oldState = ShiftAccountingState.ACTIVE_TRANSIT.name,
            newState = ShiftAccountingState.CLOSED_RECEIVABLE.name
        )

        // Propagate declared winning number & calculated Prize (matrix winning number sales * draw payoutMultiplier)
        // to ALL matching seller/rotator records for this same draw on this same date:
        // - Owner / Management on internal draws -> ALL internal sellers across the system
        // - External Administrator -> ALL external sellers belonging to that specific External Administrator
        val targetDayKey = FinishedDrawSnapshotBuilder.dayKeyOf(serverNowMillis)
        val isInternalExecutiveDeclaration = actor.roleEnum.isExecutive && draw.tenantId == SecurityConstants.TENANT_INTERNAL
        val externalAdminIdScope = if (actor.roleEnum == UserRole.ADMINISTRATOR && actor.isExternalRental) actor.id else null

        val allDraws = if (isInternalExecutiveDeclaration) dao.observeAllDraws().first() else dao.observeDrawsByTenant(draw.tenantId).first()
        val allBooths = if (isInternalExecutiveDeclaration) dao.observeAllBooths().first() else dao.observeBoothsByTenant(draw.tenantId).first()
        val allUsers = if (isInternalExecutiveDeclaration) dao.observeAllUsers().first() else dao.observeUsersByTenant(draw.tenantId).first()
        val allTickets = if (isInternalExecutiveDeclaration) dao.observeAllTickets().first() else dao.observeTicketsByTenant(draw.tenantId).first()
        val existingSnapshots = if (isInternalExecutiveDeclaration) {
            dao.observeAllFinishedDrawRecords().first()
        } else {
            dao.getFinishedDrawRecordsByTenant(draw.tenantId)
        }

        val updatedRecords = FinishedDrawSnapshotBuilder.applyDeclaredWinningNumberToRecords(
            declaredDraw = updatedDraw,
            winningNumber = cleanNum,
            targetDayKey = targetDayKey,
            allDraws = allDraws,
            allBooths = allBooths,
            allUsers = allUsers,
            allTickets = allTickets,
            existingSnapshots = existingSnapshots,
            internalSellersOnly = isInternalExecutiveDeclaration,
            serverNowMillis = serverNowMillis,
            scopedExternalAdminId = externalAdminIdScope
        )
        if (updatedRecords.isNotEmpty()) {
            dao.upsertFinishedDrawRecords(updatedRecords)
        }

        // Automatically update/create today's entry in the Daily Draw Registry table for Owner & Management
        var declaredDailyIdentifier = ""
        if (actor.roleEnum.isExecutive) {
            val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
            val existingDailyEntries = dao.getDailyDrawRegistryByTenant(draw.tenantId)
            val existingTodayEntry = existingDailyEntries.firstOrNull {
                it.id == DailyDrawRegistryBuilder.entryIdFor(draw.id, todayKey)
            }
            val declaredDailyEntry = DailyDrawRegistryBuilder.buildDeclaredWinnerEntry(
                draw = updatedDraw,
                winningNumber = cleanNum,
                actor = actor,
                existingEntry = existingTodayEntry,
                serverNowMillis = serverNowMillis
            )
            declaredDailyIdentifier = declaredDailyEntry.dailyIdentifier
            dao.upsertDailyDrawRegistryEntry(declaredDailyEntry)
        }

        // Sync ALL matching Internal System sales records -> set each Winning Number sale to "Pendiente de Pago"
        // and create/update the Owner & Management Executive Winning Draw Summary for this draw & date.
        val internalSyncPlan = if (isInternalExecutiveDeclaration) {
            syncInternalWinningSalesAndExecutiveSummary(
                actor = actor,
                declaredDraw = updatedDraw,
                dailyIdentifier = declaredDailyIdentifier,
                winningNumber = cleanNum,
                targetDateKey = targetDayKey,
                targetDateMillis = DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis),
                allDraws = allDraws,
                allBooths = allBooths,
                allUsers = allUsers,
                allTickets = allTickets,
                serverNowMillis = serverNowMillis
            )
        } else {
            syncExternalTenantWinningTicketStatuses(
                declaredDraw = updatedDraw,
                winningNumber = cleanNum,
                targetDateKey = targetDayKey,
                allTickets = allTickets
            )
            null
        }

        val totalCalculatedPrizes = internalSyncPlan?.totalPrizeAmount ?: updatedRecords.sumOf { it.equivalentPrize }
        val audienceLabel = when {
            isInternalExecutiveDeclaration -> "vendedores internos "
            externalAdminIdScope != null -> "vendedores externos del administrador ${actor.fullName} "
            else -> "vendedores "
        }
        val executiveSummaryAudit = internalSyncPlan?.let {
            " | Ventas internas actualizadas: ${it.matchedInternalSalesCount}. Boletos ganadores en Pendiente de Pago: ${it.pendingPayoutTicketCount}/${it.winningTicketCount}. Premio total: C$ ${"%.2f".format(it.totalPrizeAmount)}. Puestos internos con ganador: ${it.internalBoothsWithWinnerCount}/${it.totalInternalBoothsCount}."
        }.orEmpty()
        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "WINNING_NUMBER_DECLARED",
            entityType = "DRAW",
            entityId = draw.id,
            plainDetails = "Sorteo ${draw.name} ($targetDayKey) cerrado post-corte (${draw.cutoffTime}). Ganador oficial: $cleanNum. ${updatedRecords.size} registro(s) de ${audienceLabel}actualizados con Premio total C$ ${"%.2f".format(totalCalculatedPrizes)} (${draw.payoutMultiplier.toInt()}x). Ventas en tránsito reclasificadas a Cuentas por Cobrar.$executiveSummaryAudit"
        )
        return Result.success(updatedRecords.size)
    }

    /**
     * Persists all Internal System winning-number sales synchronization artifacts:
     * 1. Updates every matching internal `TicketSaleEntity` for `(draw, targetDateKey)`.
     * 2. Creates or modifies every matching winning number sale record to "Pendiente de Pago" (`PENDING_PAYOUT`)
     *    and removes obsolete records if the winning number was changed.
     * 3. Upserts the Owner & Management `ExecutiveWinningDrawSummaryEntity` for `(draw, targetDateKey)`.
     */
    private suspend fun syncInternalWinningSalesAndExecutiveSummary(
        actor: UserEntity,
        declaredDraw: DrawEntity,
        dailyIdentifier: String,
        winningNumber: String,
        targetDateKey: String,
        targetDateMillis: Long,
        allDraws: List<DrawEntity>,
        allBooths: List<BoothEntity>,
        allUsers: List<UserEntity>,
        allTickets: List<TicketSaleEntity>,
        serverNowMillis: Long
    ): InternalWinningPayoutSyncEngine.SyncPlan {
        val existingWinningSales = dao.getWinningNumberSalesByDrawAndDate(declaredDraw.id, targetDateKey)
        val existingSummary = dao.getExecutiveWinningDrawSummaryById(
            InternalWinningPayoutSyncEngine.summaryIdFor(declaredDraw.id, targetDateKey)
        )
        val plan = InternalWinningPayoutSyncEngine.buildSyncPlan(
            actor = actor,
            declaredDraw = declaredDraw,
            dailyIdentifier = dailyIdentifier,
            winningNumber = winningNumber,
            targetDateKey = targetDateKey,
            targetDateMillis = targetDateMillis,
            allDraws = allDraws,
            allBooths = allBooths,
            allUsers = allUsers,
            allTickets = allTickets,
            existingWinningSalesForDrawAndDate = existingWinningSales,
            existingSummary = existingSummary,
            serverNowMillis = serverNowMillis
        )
        if (plan.updatedTickets.isNotEmpty()) {
            dao.updateTickets(plan.updatedTickets)
        }
        if (plan.obsoleteWinningSaleIdsToDelete.isNotEmpty()) {
            dao.deleteWinningNumberSalesByIds(plan.obsoleteWinningSaleIdsToDelete)
        }
        if (plan.winningNumberSalesToUpsert.isNotEmpty()) {
            dao.upsertWinningNumberSales(plan.winningNumberSalesToUpsert)
        }
        dao.upsertExecutiveWinningDrawSummary(plan.executiveSummary)
        return plan
    }

    /**
     * Synchronizes matching non-internal (External Rental) ticket sales for `(declaredDraw, targetDateKey)`:
     * - Winning number lines enter `PENDING_PAYOUT` ("Pendiente de Pago") unless already `PAID`.
     * - Non-winning lines become `NO_WINNER` ONLY if they are not already `PAID` (Regla General).
     */
    private suspend fun syncExternalTenantWinningTicketStatuses(
        declaredDraw: DrawEntity,
        winningNumber: String,
        targetDateKey: String,
        allTickets: List<TicketSaleEntity>
    ) {
        val cleanWin = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        val safeMult = declaredDraw.payoutMultiplier.coerceAtLeast(1.0)
        val toUpdate = allTickets.mapNotNull { ticket ->
            if (ticket.isVoided || ticket.amount <= 0.0) return@mapNotNull null
            if (ticket.tenantId != declaredDraw.tenantId || ticket.drawId != declaredDraw.id) return@mapNotNull null
            if (DailyDrawRegistryBuilder.dayKeyOf(ticket.createdAt) != targetDateKey) return@mapNotNull null
            // Regla General: un número ganador ya Pagado (≠ Pendiente de Pago) jamás cambia de estado
            if (ticket.isPrizePaid || ticket.prizePayoutStatusEnum == PrizePayoutStatus.PAID) return@mapNotNull null

            val normalizedNum = ticket.number.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
            if (normalizedNum == cleanWin) {
                ticket.copy(
                    declaredWinningNumber = cleanWin,
                    prizeAmount = ticket.amount * safeMult,
                    prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
                    isPrizePaid = false,
                    prizePaidAt = null
                )
            } else {
                ticket.copy(
                    declaredWinningNumber = cleanWin,
                    prizeAmount = 0.0,
                    prizePayoutStatus = PrizePayoutStatus.NO_WINNER.name,
                    isPrizePaid = false,
                    prizePaidAt = null
                )
            }
        }
        if (toUpdate.isNotEmpty()) {
            dao.updateTickets(toUpdate)
        }
    }

    /**
     * Automatic Daily Draw Registry Synchronizer:
     * Automatically ensures that every draw configured/declared by Owner or Management in [tenantId]
     * has a daily database entry in `daily_draw_registry` for today's date with a unique daily identifier
     * (`SRT-YYYYMMDD-XXXX`), and transitions prior-day active entries to closed.
     */
    suspend fun syncDailyDrawRegistry(
        serverNowMillis: Long = System.currentTimeMillis(),
        tenantId: String = SecurityConstants.TENANT_INTERNAL,
        actor: UserEntity? = null
    ): Int {
        val draws = dao.observeDrawsByTenant(tenantId).first()
        var upsertedCount = 0
        if (draws.isNotEmpty()) {
            val existingEntries = dao.getDailyDrawRegistryByTenant(tenantId)
            val toUpsert = DailyDrawRegistryBuilder.buildEntriesToUpsert(
                tenantId = tenantId,
                draws = draws,
                existingEntries = existingEntries,
                serverNowMillis = serverNowMillis,
                actor = actor
            )
            if (toUpsert.isNotEmpty()) {
                val existingIds = existingEntries.map { it.id }.toSet()
                dao.upsertDailyDrawRegistryEntries(toUpsert)
                upsertedCount = toUpsert.size

                val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
                val newlyCreated = toUpsert.filter { it.id !in existingIds }
                // Guarantee that any newly generated daily draw starting as ACTIVO resets stale prior-day closed/winner flags
                val drawsById = draws.associateBy { it.id }
                newlyCreated
                    .filter {
                        it.drawDateKey == todayKey &&
                            it.winningNumber.isNullOrBlank() &&
                            it.status == DailyDrawRegistryBuilder.STATUS_ACTIVE
                    }
                    .forEach { freshEntry ->
                        val existingDraw = drawsById[freshEntry.drawId]
                        if (existingDraw != null && (existingDraw.isClosed || !existingDraw.winningNumber.isNullOrBlank() || existingDraw.isAutoBlocked)) {
                            dao.updateDraw(
                                existingDraw.copy(
                                    isClosed = false,
                                    isAutoBlocked = false,
                                    winningNumber = null
                                )
                            )
                        }
                    }

                if (newlyCreated.isNotEmpty()) {
                    val summary = newlyCreated.joinToString(", ") { "${it.dailyIdentifier} (${it.drawName} • Estado inicial: ${DailyDrawRegistryBuilder.statusDisplayLabel(it.status)})" }
                    recordAudit(
                        actor = actor,
                        tenantId = tenantId,
                        action = "DAILY_DRAW_REGISTRY_CREATED",
                        entityType = "DAILY_DRAW_REGISTRY",
                        entityId = newlyCreated.first().id,
                        plainDetails = "Registro diario automático creado (${newlyCreated.first().drawDateKey}): $summary"
                    )
                }
            }
        }

        // General daily rule: validate and automatically update all CapMode.DYNAMIC booths across the system
        validateAndUpdateDailyDynamicBoothCaps(
            serverNowMillis = serverNowMillis,
            actor = actor
        )

        return upsertedCount
    }

    data class OwnerWinningNumberModificationResult(
        val modifiedPendingCount: Int,
        val skippedNonPendingCount: Int,
        val notifiedAdminsCount: Int,
        val wasModification: Boolean,
        val winningTicketCount: Int = 0,
        val pendingPayoutTicketCount: Int = 0,
        val totalPrizeAmount: Double = 0.0,
        val internalBoothsWithWinnerCount: Int = 0,
        val totalInternalBoothsCount: Int = 0,
        val updatedInternalSalesCount: Int = 0
    )

    /**
     * Assigns an official winning number for a specific [draw] and specific date ([targetDateMillis]).
     * Accessible to Owner & Management. If a winning number is already registered for that draw & date,
     * only the Owner is permitted to modify it.
     * - When modifying an existing winning number (Owner only): ONLY updates internal Seller/Rotator
     *   records in PENDING ("Pendiente de Cobro") status and sends notifications to internal Administrators
     *   with modified vs skipped (non-pending) counts.
     * - When assigning for the first time: propagates to all matching internal Seller/Rotator records.
     */
    suspend fun declareWinningNumberForDate(
        actor: UserEntity,
        draw: DrawEntity,
        winningNumber: String,
        targetDateMillis: Long,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<OwnerWinningNumberModificationResult> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Normativa: Esta función pertenece exclusivamente a Dueño y Gerencia.")
            )
        }
        val cleanNum = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        if (cleanNum.isBlank() || cleanNum.toIntOrNull() !in 0..99) {
            return Result.failure(IllegalArgumentException("Ingrese un número ganador válido entre 00 y 99."))
        }

        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
        val targetDayKey = DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis)
        if (targetDayKey > todayKey) {
            return Result.failure(
                IllegalArgumentException("Regla general: No se puede agregar número ganador a una fecha futura ($targetDayKey) porque el sorteo aún no ha finalizado.")
            )
        }

        // General rule: any draw that has not finished yet cannot receive a winning number
        if (!DailyDrawRegistryBuilder.isDrawFinishedForDate(targetDayKey, draw.cutoffTime, serverNowMillis)) {
            return Result.failure(
                IllegalStateException("Regla general: No se puede agregar número ganador porque el sorteo '${draw.name}' aún no ha finalizado (hora de cierre: ${draw.cutoffTime}).")
            )
        }

        val existingDailyEntries = dao.getDailyDrawRegistryByTenant(draw.tenantId)
        val existingEntry = existingDailyEntries.firstOrNull {
            it.id == DailyDrawRegistryBuilder.entryIdFor(draw.id, targetDayKey)
        }

        val previousWinner = existingEntry?.winningNumber?.takeIf { it.isNotBlank() }
        val isModification = previousWinner != null

        // Only Owner can modify an already-assigned winning number for a specific draw & date
        if (isModification && actor.roleEnum != UserRole.OWNER) {
            return Result.failure(
                IllegalStateException(
                    "El sorteo '${draw.name}' del $targetDayKey ya tiene ganador declarado (Nº $previousWinner). Únicamente el Dueño puede modificar un número ganador existente."
                )
            )
        }

        val updatedDraw = if (targetDayKey == todayKey) {
            val closedDraw = draw.copy(winningNumber = cleanNum, isClosed = true)
            dao.updateDraw(closedDraw)
            dao.unrestrictNumberAcrossTenant(draw.tenantId, cleanNum)
            dao.transitionTicketsShiftState(
                drawId = draw.id,
                oldState = ShiftAccountingState.ACTIVE_TRANSIT.name,
                newState = ShiftAccountingState.CLOSED_RECEIVABLE.name
            )
            closedDraw
        } else {
            draw.copy(winningNumber = cleanNum)
        }

        val dailyEntry = DailyDrawRegistryBuilder.buildDeclaredWinnerEntry(
            draw = updatedDraw,
            winningNumber = cleanNum,
            actor = actor,
            existingEntry = existingEntry,
            serverNowMillis = serverNowMillis,
            targetDateMillis = targetDateMillis
        )
        dao.upsertDailyDrawRegistryEntry(dailyEntry)

        val isInternalExecutive = draw.tenantId == SecurityConstants.TENANT_INTERNAL
        val allDraws = if (isInternalExecutive) dao.observeAllDraws().first() else dao.observeDrawsByTenant(draw.tenantId).first()
        val allBooths = if (isInternalExecutive) dao.observeAllBooths().first() else dao.observeBoothsByTenant(draw.tenantId).first()
        val allUsers = if (isInternalExecutive) dao.observeAllUsers().first() else dao.observeUsersByTenant(draw.tenantId).first()
        val allTickets = if (isInternalExecutive) dao.observeAllTickets().first() else dao.observeTicketsByTenant(draw.tenantId).first()
        val existingSnapshots = if (isInternalExecutive) {
            dao.observeAllFinishedDrawRecords().first()
        } else {
            dao.getFinishedDrawRecordsByTenant(draw.tenantId)
        }

        // Synchronize ALL matching Internal System sales records -> set every Winning Number sale
        // to "Pendiente de Pago" and create/update the Owner & Management Executive Summary record.
        val internalSyncPlan = if (isInternalExecutive) {
            syncInternalWinningSalesAndExecutiveSummary(
                actor = actor,
                declaredDraw = updatedDraw,
                dailyIdentifier = dailyEntry.dailyIdentifier,
                winningNumber = cleanNum,
                targetDateKey = targetDayKey,
                targetDateMillis = dailyEntry.drawDateMillis,
                allDraws = allDraws,
                allBooths = allBooths,
                allUsers = allUsers,
                allTickets = allTickets,
                serverNowMillis = serverNowMillis
            )
        } else {
            syncExternalTenantWinningTicketStatuses(
                declaredDraw = updatedDraw,
                winningNumber = cleanNum,
                targetDateKey = targetDayKey,
                allTickets = allTickets
            )
            null
        }

        if (isModification && actor.roleEnum == UserRole.OWNER && isInternalExecutive) {
            val outcome = FinishedDrawSnapshotBuilder.applyOwnerWinningNumberModification(
                declaredDraw = updatedDraw,
                winningNumber = cleanNum,
                targetDayKey = targetDayKey,
                allDraws = allDraws,
                allBooths = allBooths,
                allUsers = allUsers,
                allTickets = allTickets,
                existingSnapshots = existingSnapshots,
                serverNowMillis = serverNowMillis
            )
            if (outcome.updatedPendingRecords.isNotEmpty()) {
                dao.upsertFinishedDrawRecords(outcome.updatedPendingRecords)
            }
            val notifications = FinishedDrawSnapshotBuilder.buildAdminModificationNotifications(
                owner = actor,
                draw = updatedDraw,
                dailyIdentifier = dailyEntry.dailyIdentifier,
                drawDateKey = targetDayKey,
                drawDateMillis = dailyEntry.drawDateMillis,
                previousWinningNumber = previousWinner,
                newWinningNumber = cleanNum,
                outcome = outcome,
                allUsers = allUsers,
                serverNowMillis = serverNowMillis
            )
            if (notifications.isNotEmpty()) {
                dao.insertAdminDrawNotifications(notifications)
            }

            recordAudit(
                actor = actor,
                tenantId = draw.tenantId,
                action = "OWNER_WINNING_NUMBER_MODIFIED",
                entityType = "DAILY_DRAW_REGISTRY",
                entityId = dailyEntry.id,
                plainDetails = "Dueño modificó ganador de '${draw.name}' fecha $targetDayKey (${dailyEntry.dailyIdentifier}): $previousWinner -> $cleanNum. Modificados (Pendiente de Cobro): ${outcome.totalModifiedPendingCount}, Omitidos (estado ≠ Pendiente): ${outcome.totalSkippedNonPendingCount}. ${notifications.size} administrador(es) notificados. Ventas internas actualizadas: ${internalSyncPlan?.matchedInternalSalesCount ?: 0}. Boletos ganadores (Pendiente de Pago): ${internalSyncPlan?.pendingPayoutTicketCount ?: 0}/${internalSyncPlan?.winningTicketCount ?: 0}, Premio total: C$ ${"%.2f".format(internalSyncPlan?.totalPrizeAmount ?: 0.0)}, Puestos internos con ganador: ${internalSyncPlan?.internalBoothsWithWinnerCount ?: 0}/${internalSyncPlan?.totalInternalBoothsCount ?: 0}."
            )
            return Result.success(
                OwnerWinningNumberModificationResult(
                    modifiedPendingCount = outcome.totalModifiedPendingCount,
                    skippedNonPendingCount = outcome.totalSkippedNonPendingCount,
                    notifiedAdminsCount = notifications.size,
                    wasModification = true,
                    winningTicketCount = internalSyncPlan?.winningTicketCount ?: 0,
                    pendingPayoutTicketCount = internalSyncPlan?.pendingPayoutTicketCount ?: 0,
                    totalPrizeAmount = internalSyncPlan?.totalPrizeAmount ?: 0.0,
                    internalBoothsWithWinnerCount = internalSyncPlan?.internalBoothsWithWinnerCount ?: 0,
                    totalInternalBoothsCount = internalSyncPlan?.totalInternalBoothsCount ?: 0,
                    updatedInternalSalesCount = internalSyncPlan?.matchedInternalSalesCount ?: 0
                )
            )
        }

        val updatedRecords = FinishedDrawSnapshotBuilder.applyDeclaredWinningNumberToRecords(
            declaredDraw = updatedDraw,
            winningNumber = cleanNum,
            targetDayKey = targetDayKey,
            allDraws = allDraws,
            allBooths = allBooths,
            allUsers = allUsers,
            allTickets = allTickets,
            existingSnapshots = existingSnapshots,
            internalSellersOnly = isInternalExecutive,
            serverNowMillis = serverNowMillis
        )
        if (updatedRecords.isNotEmpty()) {
            dao.upsertFinishedDrawRecords(updatedRecords)
        }

        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "WINNING_NUMBER_DECLARED_BY_DATE",
            entityType = "DAILY_DRAW_REGISTRY",
            entityId = dailyEntry.id,
            plainDetails = "Sorteo '${draw.name}' fecha $targetDayKey (${dailyEntry.dailyIdentifier}): Ganador=$cleanNum. ${updatedRecords.size} registro(s) de vendedores/rotadores internos actualizados. Ventas internas actualizadas: ${internalSyncPlan?.matchedInternalSalesCount ?: 0}. Boletos ganadores (Pendiente de Pago): ${internalSyncPlan?.pendingPayoutTicketCount ?: 0}/${internalSyncPlan?.winningTicketCount ?: 0}, Premio total: C$ ${"%.2f".format(internalSyncPlan?.totalPrizeAmount ?: 0.0)}, Puestos internos con ganador: ${internalSyncPlan?.internalBoothsWithWinnerCount ?: 0}/${internalSyncPlan?.totalInternalBoothsCount ?: 0}."
        )
        return Result.success(
            OwnerWinningNumberModificationResult(
                modifiedPendingCount = updatedRecords.size,
                skippedNonPendingCount = 0,
                notifiedAdminsCount = 0,
                wasModification = false,
                winningTicketCount = internalSyncPlan?.winningTicketCount ?: 0,
                pendingPayoutTicketCount = internalSyncPlan?.pendingPayoutTicketCount ?: 0,
                totalPrizeAmount = internalSyncPlan?.totalPrizeAmount ?: 0.0,
                internalBoothsWithWinnerCount = internalSyncPlan?.internalBoothsWithWinnerCount ?: 0,
                totalInternalBoothsCount = internalSyncPlan?.totalInternalBoothsCount ?: 0,
                updatedInternalSalesCount = internalSyncPlan?.matchedInternalSalesCount ?: 0
            )
        )
    }

    /**
     * Owner-Exclusive modification of a winning number for a specific draw on a specific date.
     * Strictly modifies ONLY internal Seller/Rotator finished draw records whose status is
     * PENDING ("Pendiente de Cobro"), recalculating their Premio. Records with any other status
     * (e.g., COLLECTED) remain untouched, and a notification is automatically sent to each internal
     * Administrator detailing the date, draw name, modified count, and skipped non-pending count.
     */
    suspend fun modifyWinningNumberByOwner(
        actor: UserEntity,
        entry: DailyDrawRegistryEntity,
        newWinningNumber: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<OwnerWinningNumberModificationResult> {
        if (actor.roleEnum != UserRole.OWNER) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Dueño tiene facultad exclusiva para modificar el número ganador de un sorteo.")
            )
        }
        val cleanNum = newWinningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        if (cleanNum.isBlank() || cleanNum.toIntOrNull() !in 0..99) {
            return Result.failure(IllegalArgumentException("Ingrese un número ganador válido entre 00 y 99."))
        }

        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
        if (!DailyDrawRegistryBuilder.isDrawFinishedForDate(entry.drawDateKey, entry.cutoffTime, serverNowMillis)) {
            return Result.failure(
                IllegalStateException("Regla general: No se puede agregar número ganador porque el sorteo '${entry.drawName}' (${entry.drawDateKey}) aún no ha finalizado (cierre: ${entry.cutoffTime}).")
            )
        }
        val liveDraw = dao.getDrawById(entry.drawId)
        val targetDraw = (liveDraw ?: DrawEntity(
            id = entry.drawId,
            tenantId = entry.tenantId,
            name = entry.drawName,
            colorHex = entry.drawColorHex,
            cutoffTime = entry.cutoffTime,
            payoutMultiplier = entry.payoutMultiplier,
            maxTotalRiskCap = entry.maxTotalRiskCap,
            winningNumber = cleanNum,
            isClosed = true
        )).copy(winningNumber = cleanNum, isClosed = true)

        if (entry.drawDateKey == todayKey && liveDraw != null) {
            dao.updateDraw(targetDraw)
            dao.unrestrictNumberAcrossTenant(targetDraw.tenantId, cleanNum)
        }

        val updatedEntry = entry.copy(
            winningNumber = cleanNum,
            status = DailyDrawRegistryBuilder.STATUS_DECLARED,
            declaredByUserId = actor.id,
            declaredByName = actor.fullName,
            updatedAt = serverNowMillis
        )
        dao.upsertDailyDrawRegistryEntry(updatedEntry)

        val isInternal = entry.tenantId == SecurityConstants.TENANT_INTERNAL
        val allDraws = if (isInternal) dao.observeAllDraws().first() else dao.observeDrawsByTenant(entry.tenantId).first()
        val allBooths = if (isInternal) dao.observeAllBooths().first() else dao.observeBoothsByTenant(entry.tenantId).first()
        val allUsers = if (isInternal) dao.observeAllUsers().first() else dao.observeUsersByTenant(entry.tenantId).first()
        val allTickets = if (isInternal) dao.observeAllTickets().first() else dao.observeTicketsByTenant(entry.tenantId).first()
        val existingSnapshots = if (isInternal) {
            dao.observeAllFinishedDrawRecords().first()
        } else {
            dao.getFinishedDrawRecordsByTenant(entry.tenantId)
        }

        val internalSyncPlan = if (isInternal) {
            syncInternalWinningSalesAndExecutiveSummary(
                actor = actor,
                declaredDraw = targetDraw,
                dailyIdentifier = entry.dailyIdentifier,
                winningNumber = cleanNum,
                targetDateKey = entry.drawDateKey,
                targetDateMillis = entry.drawDateMillis,
                allDraws = allDraws,
                allBooths = allBooths,
                allUsers = allUsers,
                allTickets = allTickets,
                serverNowMillis = serverNowMillis
            )
        } else {
            syncExternalTenantWinningTicketStatuses(
                declaredDraw = targetDraw,
                winningNumber = cleanNum,
                targetDateKey = entry.drawDateKey,
                allTickets = allTickets
            )
            null
        }

        val outcome = FinishedDrawSnapshotBuilder.applyOwnerWinningNumberModification(
            declaredDraw = targetDraw,
            winningNumber = cleanNum,
            targetDayKey = entry.drawDateKey,
            allDraws = allDraws,
            allBooths = allBooths,
            allUsers = allUsers,
            allTickets = allTickets,
            existingSnapshots = existingSnapshots,
            serverNowMillis = serverNowMillis
        )
        if (outcome.updatedPendingRecords.isNotEmpty()) {
            dao.upsertFinishedDrawRecords(outcome.updatedPendingRecords)
        }

        val notifications = if (isInternal) {
            FinishedDrawSnapshotBuilder.buildAdminModificationNotifications(
                owner = actor,
                draw = targetDraw,
                dailyIdentifier = entry.dailyIdentifier,
                drawDateKey = entry.drawDateKey,
                drawDateMillis = entry.drawDateMillis,
                previousWinningNumber = entry.winningNumber,
                newWinningNumber = cleanNum,
                outcome = outcome,
                allUsers = allUsers,
                serverNowMillis = serverNowMillis
            )
        } else {
            emptyList()
        }
        if (notifications.isNotEmpty()) {
            dao.insertAdminDrawNotifications(notifications)
        }

        val totalPrizes = internalSyncPlan?.totalPrizeAmount ?: outcome.updatedPendingRecords.sumOf { it.equivalentPrize }
        recordAudit(
            actor = actor,
            tenantId = entry.tenantId,
            action = "OWNER_WINNING_NUMBER_MODIFIED",
            entityType = "DAILY_DRAW_REGISTRY",
            entityId = entry.id,
            plainDetails = "Dueño modificó ganador de '${entry.drawName}' (${entry.drawDateKey}, ${entry.dailyIdentifier}): ${entry.winningNumber ?: "--"} -> $cleanNum. Modificados (Pendiente de Cobro): ${outcome.totalModifiedPendingCount}, Omitidos (estado ≠ Pendiente): ${outcome.totalSkippedNonPendingCount}. Ventas internas actualizadas: ${internalSyncPlan?.matchedInternalSalesCount ?: 0}, Boletos ganadores (Pendiente de Pago): ${internalSyncPlan?.pendingPayoutTicketCount ?: 0}/${internalSyncPlan?.winningTicketCount ?: 0}, Premio total: C$ ${"%.2f".format(totalPrizes)}, Puestos internos con ganador: ${internalSyncPlan?.internalBoothsWithWinnerCount ?: 0}/${internalSyncPlan?.totalInternalBoothsCount ?: 0}. ${notifications.size} administrador(es) notificados."
        )
        return Result.success(
            OwnerWinningNumberModificationResult(
                modifiedPendingCount = outcome.totalModifiedPendingCount,
                skippedNonPendingCount = outcome.totalSkippedNonPendingCount,
                notifiedAdminsCount = notifications.size,
                wasModification = true,
                winningTicketCount = internalSyncPlan?.winningTicketCount ?: 0,
                pendingPayoutTicketCount = internalSyncPlan?.pendingPayoutTicketCount ?: 0,
                totalPrizeAmount = internalSyncPlan?.totalPrizeAmount ?: 0.0,
                internalBoothsWithWinnerCount = internalSyncPlan?.internalBoothsWithWinnerCount ?: 0,
                totalInternalBoothsCount = internalSyncPlan?.totalInternalBoothsCount ?: 0,
                updatedInternalSalesCount = internalSyncPlan?.matchedInternalSalesCount ?: 0
            )
        )
    }

    /**
     * Automatic Shift-End Archiver for Sellers & Rotators:
     * Checks every finished draw in [tenantId]; if a Seller or Rotator recorded valid non-voided sales (> 0),
     * persists/updates the complete finished draw record (ID sorteo, nombre de la rifa, nombre del puesto,
     * administrador, vendedor/rotador, cantidad vendida, número ganador, premio equivalente, estado cobrado/pendiente).
     * Draws still active or without sales are strictly skipped.
     */
    suspend fun syncFinishedDrawSnapshots(
        tenantId: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        actor: UserEntity? = null,
        skipDynamicCapRecalc: Boolean = false
    ): Int {
        val draws = dao.observeDrawsByTenant(tenantId).first()
        val booths = dao.observeBoothsByTenant(tenantId).first()
        val users = dao.observeUsersByTenant(tenantId).first()
        val tickets = dao.observeTicketsByTenant(tenantId).first()
        val existingSnapshots = dao.getFinishedDrawRecordsByTenant(tenantId)

        val computed = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = tenantId,
            draws = draws,
            booths = booths,
            users = users,
            tickets = tickets,
            existingSnapshots = existingSnapshots,
            serverNowMillis = serverNowMillis
        )
        val toUpsert = FinishedDrawSnapshotBuilder.findSnapshotsToUpsert(computed, existingSnapshots)
        val newlyArchived = if (toUpsert.isNotEmpty()) {
            val existingIds = existingSnapshots.map { it.id }.toSet()
            dao.upsertFinishedDrawRecords(toUpsert)

            val archived = toUpsert.filter { it.id !in existingIds }
            if (archived.isNotEmpty()) {
                val summary = archived.joinToString("; ") { rec ->
                    "${rec.drawName}[${rec.drawId.take(8)}] Puesto=${rec.boothName} Rifa=${rec.raffleName} Admin=${rec.adminName} Vend=${rec.sellerName}(${rec.sellerRole}) Venta=C$${"%.2f".format(rec.totalSold)} Gan=${rec.winningNumber ?: "--"} Premio=C$${"%.2f".format(rec.equivalentPrize)} Estado=${rec.collectionStatus}"
                }
                recordAudit(
                    actor = actor,
                    tenantId = tenantId,
                    action = "FINISHED_DRAW_SHIFT_SAVED",
                    entityType = "FINISHED_DRAW_RECORD",
                    entityId = archived.first().id,
                    plainDetails = "Cierre automático guardado (${archived.size} registro(s) con ventas): $summary"
                )
            }
            archived
        } else {
            emptyList()
        }

        if (!skipDynamicCapRecalc) {
            // Apply general Dynamic Local Draw Cap rule across all CapMode.DYNAMIC booths
            recalculateDynamicBoothCapsForTenant(
                tenantId = tenantId,
                actor = actor,
                forceOverrideTemporary = newlyArchived.isNotEmpty()
            )
        }

        return toUpsert.size
    }

    /**
     * General Daily Rule:
     * Each calendar day (and on periodic syncs), automatically validates the dynamic local draw cap
     * specification across ALL booths configured with [CapMode.DYNAMIC] in the system, and updates
     * each booth's per-draw maximum prize caps ([BoothEntity.drawSalesLimitsCsv]) automatically.
     * On a new calendar day, prior-day temporary expansions are reset to the freshly computed dynamic caps.
     */
    suspend fun validateAndUpdateDailyDynamicBoothCaps(
        serverNowMillis: Long = System.currentTimeMillis(),
        actor: UserEntity? = null
    ): Int {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
        val lastValidatedDay = prefs.preferencesFlow.first().lastDynamicCapValidationDayKey
        val isNewDay = DynamicBoothCapCalculator.isDailyValidationDue(lastValidatedDay, serverNowMillis)

        val allTenants = (
            dao.observeAllTenants().first().map { it.tenantId } +
                dao.observeAllBooths().first().map { it.tenantId } +
                SecurityConstants.TENANT_INTERNAL
            ).filter { it.isNotBlank() }.distinct()

        // Ensure all finished draw snapshots are archived before evaluating the last 3 draws
        allTenants.forEach { tId ->
            syncFinishedDrawSnapshots(
                tenantId = tId,
                serverNowMillis = serverNowMillis,
                actor = actor,
                skipDynamicCapRecalc = true
            )
        }

        val allBooths = dao.observeAllBooths().first()
        val drawsByTenant = allTenants.associateWith { dao.observeDrawsByTenant(it).first() }
        val finishedRecordsByTenant = allTenants.associateWith { dao.getFinishedDrawRecordsByTenant(it) }

        val changes = DynamicBoothCapCalculator.evaluateDailyRolloverForAllBooths(
            booths = allBooths,
            drawsByTenant = drawsByTenant,
            finishedRecordsByTenant = finishedRecordsByTenant,
            forceOverrideTemporary = isNewDay
        )

        changes.forEach { (previousBooth, updatedBooth) ->
            dao.updateBooth(updatedBooth)
            if (actor != null) {
                recordBoothChangeHistory(
                    actor = actor,
                    currentBooth = updatedBooth,
                    previousBooth = previousBooth
                )
            }
            val evaluations = DynamicBoothCapCalculator.computeDynamicLimitsForBooth(
                booth = updatedBooth,
                tenantDraws = drawsByTenant[updatedBooth.tenantId].orEmpty(),
                finishedRecords = finishedRecordsByTenant[updatedBooth.tenantId].orEmpty()
            )
            val detailSummary = evaluations.values.joinToString(", ") { eval ->
                "${eval.drawName}: suma(${eval.sampleCount})=C$${"%.2f".format(eval.sumOfLastDraws)} -> prom=C$${"%.2f".format(eval.averageAmount)} -> tope=C$${"%.2f".format(eval.adjustedDynamicCap)}"
            }
            recordAudit(
                actor = actor,
                tenantId = updatedBooth.tenantId,
                action = "BOOTH_DYNAMIC_CAP_DAILY_UPDATED",
                entityType = "BOOTH",
                entityId = updatedBooth.id,
                plainDetails = "Validación automática diaria ($todayKey) en puesto '${updatedBooth.name}' (últimos 3 sorteos del mismo nombre, mín. C$ 5,000): $detailSummary"
            )
        }

        if (isNewDay) {
            prefs.setLastDynamicCapValidationDayKey(todayKey)
            val dynamicTotal = allBooths.count { it.capModeEnum == CapMode.DYNAMIC }
            recordAudit(
                actor = actor,
                tenantId = SecurityConstants.TENANT_INTERNAL,
                action = "DAILY_DYNAMIC_CAP_VALIDATION",
                entityType = "SYSTEM",
                entityId = todayKey,
                plainDetails = "Validación diaria automática de tope dinámico ejecutada ($todayKey): $dynamicTotal puesto(s) dinámico(s) evaluado(s), ${changes.size} actualizado(s)."
            )
        }

        return changes.size
    }

    /**
     * General Dynamic Local Draw Cap rule:
     * For every booth configured with [CapMode.DYNAMIC], calculates the sum and average of the
     * last 3 finished draws of the same draw name belonging to that booth (minimum C$ 5,000.00),
     * and persists the updated per-draw local caps into [BoothEntity.drawSalesLimitsCsv].
     */
    suspend fun recalculateDynamicBoothCapsForTenant(
        tenantId: String,
        actor: UserEntity? = null,
        forceOverrideTemporary: Boolean = false
    ): Int {
        val booths = dao.observeBoothsByTenant(tenantId).first()
        val dynamicBooths = booths.filter { it.capModeEnum == CapMode.DYNAMIC }
        if (dynamicBooths.isEmpty()) return 0

        val draws = dao.observeDrawsByTenant(tenantId).first()
        val finishedRecords = dao.getFinishedDrawRecordsByTenant(tenantId)
        var updatedCount = 0

        dynamicBooths.forEach { booth ->
            if (!forceOverrideTemporary && booth.isLimitTemporary) return@forEach
            val updated = DynamicBoothCapCalculator.applyDynamicCapsIfChanged(
                booth = booth,
                tenantDraws = draws,
                finishedRecords = finishedRecords,
                clearTemporaryFlag = forceOverrideTemporary
            ) ?: return@forEach

            dao.updateBooth(updated)
            if (actor != null) {
                recordBoothChangeHistory(
                    actor = actor,
                    currentBooth = updated,
                    previousBooth = booth
                )
            }
            val evaluations = DynamicBoothCapCalculator.computeDynamicLimitsForBooth(updated, draws, finishedRecords)
            val detailSummary = evaluations.values.joinToString(", ") { eval ->
                "${eval.drawName}: suma(${eval.sampleCount})=C$${"%.2f".format(eval.sumOfLastDraws)} -> prom=C$${"%.2f".format(eval.averageAmount)} -> tope=C$${"%.2f".format(eval.adjustedDynamicCap)}"
            }
            recordAudit(
                actor = actor,
                tenantId = tenantId,
                action = "BOOTH_DYNAMIC_CAP_RECALCULATED",
                entityType = "BOOTH",
                entityId = updated.id,
                plainDetails = "Tope dinámico actualizado automáticamente en puesto '${updated.name}' (regla últimos 3 sorteos del mismo nombre, mín. C$ 5,000): $detailSummary"
            )
            updatedCount++
        }
        return updatedCount
    }

    // --- 5. Booths / Points of Sale Management (Administrator-Exclusive Creation & Configuration) ---
    suspend fun createBooth(
        actor: UserEntity,
        raffleId: String,
        name: String,
        location: String,
        receiptIconKey: String,
        customLogoUri: String = "",
        assignedSellerId: String,
        salesLimit: Double,
        permittedDrawIds: List<String>,
        drawSalesLimits: Map<String, Double> = emptyMap(),
        capMode: CapMode,
        salesRegime: SalesRegime,
        physicalPrintEnabled: Boolean
    ): Result<BoothEntity> {
        // Finalized Governance: Strictly Administrator-exclusive post creation
        if (actor.roleEnum != UserRole.ADMINISTRATOR) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente los Administradores tienen facultad exclusiva para crear y gestionar puestos de venta.")
            )
        }
        val targetRaffleId = raffleId.trim().ifBlank { actor.assignedRaffleId }
        val officialRaffle = if (targetRaffleId.isNotBlank()) dao.getRaffleNameById(targetRaffleId) else null
        if (officialRaffle == null) {
            return Result.failure(
                IllegalArgumentException("Normativa: Debe seleccionar un Nombre de Rifa del catálogo oficial preconfigurado por Gerencia/Dueño.")
            )
        }
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("El Nombre del Puesto (identificador contable separado) es obligatorio."))
        }
        val validIcon = BoothReceiptIcon.entries.firstOrNull { it.name == receiptIconKey }
            ?: BoothReceiptIcon.STORE
        if (salesLimit <= 0.0) {
            return Result.failure(IllegalArgumentException("El límite de venta por número (C$) es obligatorio y debe ser mayor a 0."))
        }
        val seller = dao.getUserById(assignedSellerId)
            ?: return Result.failure(IllegalArgumentException("Debe asignar un Vendedor/Rotador preexistente en la base de datos."))
        if (seller.tenantId != actor.tenantId) {
            return Result.failure(IllegalStateException("Aislamiento Multi-Tenant: El vendedor no pertenece a este entorno."))
        }
        val sellerBelongsToAdmin = seller.administratorId == actor.id || seller.createdByUserId == actor.id
        if (!seller.roleEnum.isStandardSeller || !sellerBelongsToAdmin) {
            return Result.failure(IllegalStateException("Normativa: Solo puede asignar puestos a Vendedores/Rotadores asignados o agregados por usted."))
        }
        val existingTenantBooths = dao.observeBoothsByTenant(actor.tenantId).first()
        val alreadyAssignedBooth = existingTenantBooths.firstOrNull { it.assignedSellerId == seller.id }
        val hasLiveAssignedBooth = seller.assignedBoothId.isNotBlank() &&
            existingTenantBooths.any { it.id == seller.assignedBoothId }
        if (alreadyAssignedBooth != null || hasLiveAssignedBooth) {
            val occupiedName = alreadyAssignedBooth?.name ?: seller.assignedBoothName.ifBlank { "otro puesto" }
            return Result.failure(
                IllegalStateException("Normativa RRHH: ${seller.fullName} ya está asignado a '$occupiedName'. Un vendedor/rotador solo puede corresponder a un puesto a la vez.")
            )
        }
        if (permittedDrawIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Debe asociar al menos un sorteo permitido al puesto."))
        }

        val currentBoothCount = dao.countBoothsByAdmin(actor.id)
        if (currentBoothCount >= actor.maxBoothQuota) {
            return Result.failure(
                IllegalStateException("Límite máximo de puestos alcanzado ($currentBoothCount/${actor.maxBoothQuota}).")
            )
        }

        val cleanPerNumberLimit = salesLimit.coerceAtLeast(1.0)
        val resolvedDrawLimits = if (capMode == CapMode.DYNAMIC) {
            val tenantDrawsById = dao.observeDrawsByTenant(actor.tenantId).first().associateBy { it.id }
            permittedDrawIds.associateWith { drawId ->
                val draw = tenantDrawsById[drawId]
                if (draw != null) {
                    DynamicBoothCapCalculator.evaluateDrawForBooth("", draw, emptyList()).adjustedDynamicCap
                } else {
                    DynamicBoothCapCalculator.MIN_DYNAMIC_CAP
                }
            }
        } else {
            permittedDrawIds.associateWith { drawId ->
                val provided = drawSalesLimits[drawId]
                if (drawSalesLimits.isNotEmpty() && (provided == null || provided <= 0.0)) {
                    return Result.failure(
                        IllegalArgumentException("Debe asignar un tope de premio local mayor a 0 (C$) para cada sorteo seleccionado.")
                    )
                }
                (provided ?: cleanPerNumberLimit).coerceAtLeast(1.0)
            }
        }
        val cleanLogoUri = customLogoUri.trim()
        // Mandatory Rule: Every newly created Booth receives a unique Booth ID (PST-XXXX) in the database
        val assignedBoothCode = generateUniqueBoothCode()

        // Automatically inherit Internal / External classification from the creating Administrator
        val booth = BoothEntity(
            boothCode = assignedBoothCode,
            tenantId = actor.tenantId,
            adminId = actor.id,
            raffleId = officialRaffle.id,
            raffleName = officialRaffle.name,
            name = name.trim(),
            location = location.trim().ifBlank { "Puesto Principal" },
            receiptIconKey = validIcon.name,
            customLogoUri = cleanLogoUri,
            assignedSellerId = assignedSellerId,
            salesLimit = cleanPerNumberLimit,
            baselineSalesLimit = cleanPerNumberLimit,
            isLimitTemporary = false,
            permittedDrawIdsCsv = permittedDrawIds.joinToString(","),
            drawSalesLimitsCsv = BoothEntity.encodeDrawSalesLimitsCsv(resolvedDrawLimits),
            capMode = capMode.name,
            salesRegime = salesRegime.name,
            physicalPrintEnabled = physicalPrintEnabled,
            isSuspended = false,
            isExternalRental = actor.isExternalRental,
            externalCompanyName = actor.externalCompanyName
        )
        dao.insertBooth(booth)
        // Update Seller / Rotator user record with assigned booth for HR control
        dao.updateUser(
            seller.copy(
                assignedBoothId = booth.id,
                assignedBoothName = booth.name
            )
        )
        // Automatically log Rotator booth movement history for HR payroll calculation
        if (seller.roleEnum == UserRole.ROTATOR) {
            val movementWage = if (seller.compEnum == CompensationType.FIXED) {
                seller.dailyWage.takeIf { it > 0.0 } ?: (seller.shift1Wage + seller.shift2Wage + seller.shift3Wage)
            } else 0.0
            val movement = SubstituteShiftEntity(
                tenantId = actor.tenantId,
                rotatorId = seller.id,
                rotatorName = seller.fullName,
                absentSellerId = "",
                absentSellerName = "Asignación de Puesto",
                boothId = booth.id,
                boothName = booth.name,
                shiftName = "Asignación de Puesto",
                shiftWageAmount = movementWage,
                durationMinutes = 480,
                foodExpense = 0.0,
                viaticosExpense = 0.0,
                transportExpense = 0.0,
                expensesClaimedInCashier = false
            )
            dao.insertSubstituteShift(movement)
            recordAudit(
                actor = actor,
                tenantId = actor.tenantId,
                action = "ROTATOR_BOOTH_MOVEMENT",
                entityType = "SUBSTITUTE_SHIFT",
                entityId = movement.id,
                plainDetails = "Rotador ${seller.fullName} asignado al puesto '${booth.name}' por Admin ${actor.username}. Crédito movimiento RRHH: C$ ${"%.2f".format(movementWage)}."
            )
        }
        recordBoothChangeHistory(
            actor = actor,
            currentBooth = booth,
            previousBooth = null
        )
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "BOOTH_CREATED",
            entityType = "BOOTH",
            entityId = booth.id,
            plainDetails = "ID Puesto='${booth.boothCode}' | Rifa='${booth.raffleName}' | Puesto='${booth.name}' (${booth.location}) creado por Admin. LogoGuardadoBD=${cleanLogoUri.isNotBlank()}, Vendedor=${seller.username}, LímitePorNúmero=C$ ${"%.2f".format(booth.salesLimit)}, TopesLocalesSorteos=${resolvedDrawLimits.size}, Clasificación=${if (booth.isExternalRental) "EXTERNO (${booth.externalCompanyName})" else "INTERNO"}"
        )
        return Result.success(booth)
    }

    /**
     * Generates a guaranteed-unique Booth ID (e.g., PST-0001, PST-0002, ...) checked against the database.
     */
    private suspend fun generateUniqueBoothCode(): String {
        val existingCodes = dao.getAllBoothCodes().map { it.uppercase() }.toSet()
        val maxExistingSeq = existingCodes.mapNotNull { code ->
            if (code.startsWith("PST-")) code.removePrefix("PST-").toIntOrNull() else null
        }.maxOrNull() ?: 0
        var seq = maxExistingSeq + 1
        while (seq < maxExistingSeq + 1000) {
            val candidate = "PST-%04d".format(seq)
            if (candidate !in existingCodes && dao.getBoothByCode(candidate) == null) {
                return candidate
            }
            seq++
        }
        return "PST-${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
    }

    suspend fun updateBoothByAdmin(
        actor: UserEntity,
        booth: BoothEntity,
        raffleId: String,
        name: String,
        location: String,
        receiptIconKey: String,
        customLogoUri: String = booth.customLogoUri,
        assignedSellerId: String,
        salesLimit: Double,
        permittedDrawIds: List<String>,
        drawSalesLimits: Map<String, Double> = emptyMap(),
        capMode: CapMode,
        salesRegime: SalesRegime,
        physicalPrintEnabled: Boolean
    ): Result<BoothEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || booth.adminId != actor.id) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador propietario puede gestionar y modificar este puesto.")
            )
        }
        val targetRaffleId = raffleId.trim().ifBlank { booth.raffleId.ifBlank { actor.assignedRaffleId } }
        val officialRaffle = if (targetRaffleId.isNotBlank()) dao.getRaffleNameById(targetRaffleId) else null
        if (officialRaffle == null) {
            return Result.failure(IllegalArgumentException("Debe seleccionar un Nombre de Rifa del catálogo oficial."))
        }
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("El Nombre del Puesto (identificador contable separado) es obligatorio."))
        }
        val validIcon = BoothReceiptIcon.entries.firstOrNull { it.name == receiptIconKey }
            ?: BoothReceiptIcon.STORE
        if (salesLimit <= 0.0) {
            return Result.failure(IllegalArgumentException("El límite de venta por número (C$) debe ser mayor a 0."))
        }
        if (permittedDrawIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Debe asociar al menos un sorteo al puesto."))
        }
        val seller = dao.getUserById(assignedSellerId)
            ?: return Result.failure(IllegalArgumentException("Debe asignar un Vendedor/Rotador preexistente."))
        val sellerBelongsToAdmin = seller.administratorId == actor.id || seller.createdByUserId == actor.id
        val isKeepingCurrentSeller = seller.id == booth.assignedSellerId
        if (!seller.roleEnum.isStandardSeller || (!sellerBelongsToAdmin && !isKeepingCurrentSeller)) {
            return Result.failure(IllegalStateException("Normativa: Solo puede asignar Vendedores/Rotadores asignados o agregados por usted."))
        }
        val existingTenantBooths = dao.observeBoothsByTenant(booth.tenantId).first()
        val otherAssignedBooth = existingTenantBooths.firstOrNull { it.id != booth.id && it.assignedSellerId == seller.id }
        val hasOtherLiveAssignedBooth = seller.assignedBoothId.isNotBlank() &&
            seller.assignedBoothId != booth.id &&
            existingTenantBooths.any { it.id == seller.assignedBoothId }
        if (otherAssignedBooth != null || hasOtherLiveAssignedBooth) {
            val occupiedName = otherAssignedBooth?.name ?: seller.assignedBoothName.ifBlank { "otro puesto" }
            return Result.failure(
                IllegalStateException("Normativa RRHH: ${seller.fullName} ya está asignado a '$occupiedName'. Un vendedor/rotador solo puede corresponder a un puesto a la vez.")
            )
        }
        val cleanPerNumberLimit = salesLimit.coerceAtLeast(1.0)
        val existingDrawLimits = booth.drawSalesLimitsMap
        val resolvedDrawLimits = if (capMode == CapMode.DYNAMIC) {
            val tenantDrawsById = dao.observeDrawsByTenant(booth.tenantId).first().associateBy { it.id }
            val finishedRecords = dao.getFinishedDrawRecordsByTenant(booth.tenantId)
            permittedDrawIds.associateWith { drawId ->
                val draw = tenantDrawsById[drawId]
                if (draw != null) {
                    DynamicBoothCapCalculator.evaluateDrawForBooth(booth.id, draw, finishedRecords).adjustedDynamicCap
                } else {
                    DynamicBoothCapCalculator.MIN_DYNAMIC_CAP
                }
            }
        } else {
            permittedDrawIds.associateWith { drawId ->
                val provided = drawSalesLimits[drawId]
                if (drawSalesLimits.isNotEmpty() && (provided == null || provided <= 0.0)) {
                    return Result.failure(
                        IllegalArgumentException("Debe asignar un tope de premio local mayor a 0 (C$) para cada sorteo seleccionado.")
                    )
                }
                (provided ?: existingDrawLimits[drawId] ?: cleanPerNumberLimit).coerceAtLeast(1.0)
            }
        }
        val cleanLogoUri = customLogoUri.trim()
        val updated = booth.copy(
            raffleId = officialRaffle.id,
            raffleName = officialRaffle.name,
            name = name.trim(),
            location = location.trim().ifBlank { "Puesto Principal" },
            receiptIconKey = validIcon.name,
            customLogoUri = cleanLogoUri,
            assignedSellerId = assignedSellerId,
            salesLimit = cleanPerNumberLimit,
            baselineSalesLimit = cleanPerNumberLimit,
            isLimitTemporary = false,
            permittedDrawIdsCsv = permittedDrawIds.joinToString(","),
            drawSalesLimitsCsv = BoothEntity.encodeDrawSalesLimitsCsv(resolvedDrawLimits),
            capMode = capMode.name,
            salesRegime = salesRegime.name,
            physicalPrintEnabled = physicalPrintEnabled,
            isExternalRental = actor.isExternalRental,
            externalCompanyName = actor.externalCompanyName
        )
        dao.updateBooth(updated)

        // Sync UserEntity assignedBoothId/assignedBoothName for HR tracking
        val previousSellerId = booth.assignedSellerId
        val previousSeller = if (previousSellerId.isNotBlank() && previousSellerId != seller.id) {
            dao.getUserById(previousSellerId)
        } else null
        if (previousSeller != null) {
            val stillHasOtherBooth = existingTenantBooths.any { it.id != booth.id && it.assignedSellerId == previousSeller.id }
            if (!stillHasOtherBooth) {
                dao.updateUser(
                    previousSeller.copy(
                        assignedBoothId = "",
                        assignedBoothName = ""
                    )
                )
            }
        }
        dao.updateUser(
            seller.copy(
                assignedBoothId = updated.id,
                assignedBoothName = updated.name
            )
        )

        // Automatically record Rotator movement history when a Rotator is assigned/moved to this booth
        if (seller.roleEnum == UserRole.ROTATOR && previousSellerId != seller.id) {
            val movementWage = if (seller.compEnum == CompensationType.FIXED) {
                seller.dailyWage.takeIf { it > 0.0 } ?: (seller.shift1Wage + seller.shift2Wage + seller.shift3Wage)
            } else 0.0
            val movement = SubstituteShiftEntity(
                tenantId = updated.tenantId,
                rotatorId = seller.id,
                rotatorName = seller.fullName,
                absentSellerId = "",
                absentSellerName = previousSeller?.let { "Relevo de ${it.fullName}" } ?: "Asignación de Puesto",
                boothId = updated.id,
                boothName = updated.name,
                shiftName = "Movimiento / Rotación de Puesto",
                shiftWageAmount = movementWage,
                durationMinutes = 480,
                foodExpense = 0.0,
                viaticosExpense = 0.0,
                transportExpense = 0.0,
                expensesClaimedInCashier = false
            )
            dao.insertSubstituteShift(movement)
            recordAudit(
                actor = actor,
                tenantId = updated.tenantId,
                action = "ROTATOR_BOOTH_MOVEMENT",
                entityType = "SUBSTITUTE_SHIFT",
                entityId = movement.id,
                plainDetails = "Rotador ${seller.fullName} movido/asignado al puesto '${updated.name}' (${movement.absentSellerName}). Crédito movimiento RRHH: C$ ${"%.2f".format(movementWage)}."
            )
        }

        recordBoothChangeHistory(
            actor = actor,
            currentBooth = updated,
            previousBooth = booth
        )
        recordAudit(
            actor = actor,
            tenantId = booth.tenantId,
            action = "BOOTH_UPDATED_BY_ADMIN",
            entityType = "BOOTH",
            entityId = booth.id,
            plainDetails = "Rifa='${updated.raffleName}' | Puesto '${booth.name}'->'${updated.name}' actualizado por Admin. LogoGuardadoBD=${cleanLogoUri.isNotBlank()}, Vendedor=${seller.username}, LímitePorNúmero=C$ ${"%.2f".format(updated.salesLimit)}, TopesLocalesSorteos=${resolvedDrawLimits.size}"
        )
        return Result.success(updated)
    }

    suspend fun expandBoothLimit(
        actor: UserEntity,
        booth: BoothEntity,
        drawId: String,
        newMaxPrizePerNumber: Double,
        isTemporary: Boolean,
        addedAmount: Double? = null,
        applyToAllDraws: Boolean = false
    ): Result<String> {
        val liveBooth = dao.getBoothById(booth.id) ?: booth
        if (actor.roleEnum != UserRole.ADMINISTRATOR || liveBooth.adminId != actor.id) {
            return Result.failure(IllegalStateException("Normativa: Solo el Administrador propietario puede ajustar el tope del puesto."))
        }

        val targetDraws: List<DrawEntity> = if (applyToAllDraws) {
            val tenantDraws = dao.observeDrawsByTenant(liveBooth.tenantId).first()
            val permitted = liveBooth.permittedDrawIds.toSet()
            val scoped = if (permitted.isNotEmpty()) tenantDraws.filter { it.id in permitted } else tenantDraws
            if (scoped.isEmpty()) {
                return Result.failure(IllegalArgumentException("Este puesto no tiene sorteos habilitados para ajustar el tope."))
            }
            scoped
        } else {
            if (drawId.isBlank()) {
                return Result.failure(IllegalArgumentException("Debe seleccionar el sorteo al cual desea ajustar el tope de premio."))
            }
            val targetDraw = dao.getDrawById(drawId)
                ?: return Result.failure(IllegalArgumentException("El sorteo seleccionado no existe."))
            if (liveBooth.permittedDrawIds.isNotEmpty() && drawId !in liveBooth.permittedDrawIds) {
                return Result.failure(IllegalStateException("El sorteo '${targetDraw.name}' no está habilitado en este puesto."))
            }
            listOf(targetDraw)
        }

        val adjustment = try {
            DynamicBoothCapCalculator.applyManualOrTemporaryCapAdjustment(
                booth = liveBooth,
                targetDraws = targetDraws,
                addedAmount = addedAmount,
                directTargetCap = if (addedAmount == null) newMaxPrizePerNumber else null,
                isTemporary = isTemporary
            )
        } catch (e: IllegalArgumentException) {
            return Result.failure(e)
        }

        val updated = adjustment.updatedBooth
        dao.updateBooth(updated)
        recordBoothChangeHistory(
            actor = actor,
            currentBooth = updated,
            previousBooth = liveBooth
        )

        val modeLabel = if (isTemporary) "TEMPORAL" else "PERMANENTE"
        val breakdown = adjustment.drawAdjustments.joinToString("; ") { item ->
            val deltaPart = if (addedAmount != null) {
                " (+C$ ${"%.2f".format(addedAmount)})"
            } else {
                ""
            }
            "Sorteo '${item.drawName}': C$ ${"%.2f".format(item.previousCap)}$deltaPart -> C$ ${"%.2f".format(item.newCap)}"
        }
        val salesLimitNote = if (adjustment.newSalesLimit > adjustment.previousSalesLimit + 0.009) {
            " | Límite/Nº auto-ajustado: C$ ${"%.2f".format(adjustment.previousSalesLimit)} -> C$ ${"%.2f".format(adjustment.newSalesLimit)}"
        } else {
            ""
        }

        recordAudit(
            actor = actor,
            tenantId = liveBooth.tenantId,
            action = if (isTemporary) "BOOTH_LIMIT_EXPANDED_TEMP" else "BOOTH_LIMIT_EXPANDED_PERM",
            entityType = "BOOTH",
            entityId = liveBooth.id,
            plainDetails = "Puesto '${liveBooth.name}' ($modeLabel) • $breakdown$salesLimitNote"
        )

        val userSummary = if (adjustment.drawAdjustments.size == 1) {
            val item = adjustment.drawAdjustments.first()
            if (addedAmount != null) {
                "Se agregó +C$ ${"%.2f".format(addedAmount)} al tope ${if (isTemporary) "temporal" else "permanente"} de '${item.drawName}' en ${liveBooth.name}. Nuevo tope activo: C$ ${"%.2f".format(item.newCap)}."
            } else {
                "Tope ${if (isTemporary) "temporal" else "permanente"} de '${item.drawName}' en ${liveBooth.name} actualizado automáticamente a C$ ${"%.2f".format(item.newCap)}."
            }
        } else {
            if (addedAmount != null) {
                "Se agregó +C$ ${"%.2f".format(addedAmount)} al tope ${if (isTemporary) "temporal" else "permanente"} de ${adjustment.drawAdjustments.size} sorteos en ${liveBooth.name} y se aplicó automáticamente en el sistema."
            } else {
                "Tope ${if (isTemporary) "temporal" else "permanente"} de ${adjustment.drawAdjustments.size} sorteos en ${liveBooth.name} actualizado automáticamente a C$ ${"%.2f".format(newMaxPrizePerNumber)}."
            }
        }
        return Result.success(userSummary)
    }

    suspend fun updateBoothConfig(
        actor: UserEntity,
        booth: BoothEntity,
        salesRegime: SalesRegime,
        capMode: CapMode,
        physicalPrintEnabled: Boolean,
        isSuspended: Boolean
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || booth.adminId != actor.id) {
            return Result.failure(IllegalStateException("Normativa: Únicamente el Administrador propietario puede modificar o suspender puestos."))
        }
        val baseUpdated = booth.copy(
            salesRegime = salesRegime.name,
            capMode = capMode.name,
            physicalPrintEnabled = physicalPrintEnabled,
            isSuspended = isSuspended
        )
        val updated = if (capMode == CapMode.DYNAMIC) {
            val draws = dao.observeDrawsByTenant(booth.tenantId).first()
            val finishedRecords = dao.getFinishedDrawRecordsByTenant(booth.tenantId)
            DynamicBoothCapCalculator.applyDynamicCapsIfChanged(
                booth = baseUpdated,
                tenantDraws = draws,
                finishedRecords = finishedRecords,
                clearTemporaryFlag = booth.capModeEnum != CapMode.DYNAMIC
            ) ?: baseUpdated
        } else {
            baseUpdated
        }
        dao.updateBooth(updated)
        recordBoothChangeHistory(
            actor = actor,
            currentBooth = updated,
            previousBooth = booth
        )
        recordAudit(
            actor = actor,
            tenantId = booth.tenantId,
            action = "BOOTH_MODIFIED",
            entityType = "BOOTH",
            entityId = booth.id,
            plainDetails = "Puesto '${booth.name}': Régimen ${booth.salesRegime}->${salesRegime.name}, Tope ${booth.capMode}->${capMode.name}, Impresión=$physicalPrintEnabled, Suspendido=$isSuspended"
        )
        return Result.success(Unit)
    }

    private suspend fun recordBoothChangeHistory(
        actor: UserEntity,
        currentBooth: BoothEntity,
        previousBooth: BoothEntity?
    ) {
        val tenantDraws = dao.observeDrawsByTenant(currentBooth.tenantId).first()
        val drawNameById = tenantDraws.associate { it.id to it.name }
        fun resolveDrawNames(b: BoothEntity): String {
            val entries = b.permittedDrawIds.mapNotNull { id ->
                val dName = drawNameById[id] ?: return@mapNotNull null
                val cap = b.localSalesCapForDraw(id)
                "$dName (Premio máx. C$ ${"%.0f".format(cap)})"
            }
            return if (entries.isNotEmpty()) entries.joinToString(", ") else "${b.permittedDrawIds.size} sorteos"
        }
        val currentSellerName = currentBooth.assignedSellerId
            .takeIf { it.isNotBlank() }
            ?.let { dao.getUserById(it)?.fullName }
            ?: "Sin asignar"
        val previousSellerName = previousBooth?.let { prev ->
            prev.assignedSellerId
                .takeIf { it.isNotBlank() }
                ?.let { dao.getUserById(it)?.fullName }
                ?: "Sin asignar"
        }
        dao.insertBoothChangeHistory(
            BoothChangeHistoryEntity(
                tenantId = currentBooth.tenantId,
                boothId = currentBooth.id,
                adminId = currentBooth.adminId,
                actionType = if (previousBooth == null) "CREADO" else "MODIFICADO",
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                raffleName = currentBooth.raffleName,
                boothName = currentBooth.name,
                location = currentBooth.location,
                assignedSellerName = currentSellerName,
                salesLimit = currentBooth.salesLimit,
                permittedDrawNames = resolveDrawNames(currentBooth),
                capModeLabel = currentBooth.capModeEnum.labelEs,
                salesRegimeLabel = currentBooth.salesRegimeEnum.labelEs,
                physicalPrintEnabled = currentBooth.physicalPrintEnabled,
                isSuspended = currentBooth.isSuspended,
                previousRaffleName = previousBooth?.raffleName,
                previousBoothName = previousBooth?.name,
                previousLocation = previousBooth?.location,
                previousAssignedSellerName = previousSellerName,
                previousSalesLimit = previousBooth?.salesLimit,
                previousPermittedDrawNames = previousBooth?.let { resolveDrawNames(it) },
                previousCapModeLabel = previousBooth?.capModeEnum?.labelEs,
                previousSalesRegimeLabel = previousBooth?.salesRegimeEnum?.labelEs,
                previousPhysicalPrintEnabled = previousBooth?.physicalPrintEnabled,
                previousIsSuspended = previousBooth?.isSuspended,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteBoothPermanently(actor: UserEntity, booth: BoothEntity): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Prohibido: Un Administrador no puede eliminar puestos, solo suspenderlos o modificarlos. Exclusivo de Gerencia/Dueño."))
        }
        dao.deleteBoothById(booth.id)
        if (booth.assignedSellerId.isNotBlank()) {
            val assignedUser = dao.getUserById(booth.assignedSellerId)
            if (assignedUser != null && assignedUser.assignedBoothId == booth.id) {
                dao.updateUser(
                    assignedUser.copy(
                        assignedBoothId = "",
                        assignedBoothName = ""
                    )
                )
            }
        }
        recordAudit(
            actor = actor,
            tenantId = booth.tenantId,
            action = "BOOTH_DELETED_PERMANENT",
            entityType = "BOOTH",
            entityId = booth.id,
            plainDetails = "Puesto '${booth.name}' eliminado definitivamente por ${actor.roleEnum.labelEs}."
        )
        return Result.success(Unit)
    }

    // --- 6. Targeted Promotions ---
    suspend fun createPromotion(
        actor: UserEntity,
        title: String,
        description: String,
        targetBoothId: String
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive && actor.roleEnum != UserRole.ADMINISTRATOR) {
            return Result.failure(IllegalStateException("Sin permisos para crear promociones."))
        }
        val promo = PromotionEntity(
            tenantId = actor.tenantId,
            title = title.trim(),
            description = description.trim(),
            targetBoothId = targetBoothId,
            isActive = true,
            sellerPrintEnabled = true
        )
        dao.insertPromotion(promo)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "PROMOTION_ASSIGNED",
            entityType = "PROMOTION",
            entityId = promo.id,
            plainDetails = "Promoción '${promo.title}' asignada al puesto $targetBoothId"
        )
        return Result.success(Unit)
    }

    suspend fun togglePromotionSellerPrint(actor: UserEntity, promo: PromotionEntity, printEnabled: Boolean) {
        dao.updatePromotion(promo.copy(sellerPrintEnabled = printEnabled))
        recordAudit(
            actor = actor,
            tenantId = promo.tenantId,
            action = "PROMOTION_PRINT_TOGGLE",
            entityType = "PROMOTION",
            entityId = promo.id,
            plainDetails = "Vendedor ${actor.username} cambió impresión en boleto de '${promo.title}' a $printEnabled"
        )
    }

    suspend fun revokePromotion(actor: UserEntity, promo: PromotionEntity) {
        dao.deletePromotionById(promo.id)
        recordAudit(
            actor = actor,
            tenantId = promo.tenantId,
            action = "PROMOTION_REVOKED",
            entityType = "PROMOTION",
            entityId = promo.id,
            plainDetails = "Promoción '${promo.title}' revocada y removida automáticamente del puesto ${promo.targetBoothId}"
        )
    }

    // --- 7. POS Ticket Sales Execution (P0 Restricted Rules 0-5 + Optional Customer/Loyalty + Multi-Currency) ---
    suspend fun executeTicketSale(
        seller: UserEntity,
        draw: DrawEntity,
        booth: BoothEntity?,
        cart: List<CartLineItem>,
        customer: CustomerEntity?,
        customerName: String,
        customerPhone: String,
        paymentMethod: PaymentMethod,
        currency: CurrencyCode = CurrencyCode.NIO,
        useLoyaltyFreeTicket: Boolean = false,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        targetDrawDateMillis: Long? = null
    ): Result<TicketReceiptResult> {
        val sysPrefs = prefs.preferencesFlow.first()
        if (!seller.roleEnum.isStandardSeller) {
            return Result.failure(IllegalStateException("Normativa POS: La venta de boletos es exclusiva para Vendedores y Rotadores/Suplentes."))
        }
        if (sysPrefs.globalOperationsPaused) {
            return Result.failure(IllegalStateException("Operaciones globales pausadas por el Dueño."))
        }
        if (draw.isClosed) {
            return Result.failure(IllegalStateException("El sorteo '${draw.name}' ya cerró."))
        }
        if (draw.isAutoBlocked) {
            return Result.failure(IllegalStateException("Sorteo bloqueado automáticamente por Límite Máximo de Riesgo Total. Requiere desbloqueo 2FA del Dueño."))
        }
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val effectiveSaleMillis = if (targetDrawDateMillis != null) {
            TicketReplicationEvaluator.resolveEffectiveSaleTimestampForDate(
                targetDateMillis = targetDrawDateMillis,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        } else {
            serverNowMillis
        }
        val effectiveDateKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveSaleMillis, timeZone)
        val effectiveDateDisplay = DailyDrawRegistryBuilder.displayDateOf(effectiveSaleMillis, timeZone)
        if (effectiveDateKey < todayKey) {
            return Result.failure(IllegalStateException("No se permiten ventas para una fecha pasada ($effectiveDateDisplay)."))
        }
        if (effectiveDateKey == todayKey && !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)) {
            recordAudit(
                actor = seller,
                tenantId = draw.tenantId,
                action = "POS_SALE_BLOCKED_CUTOFF",
                entityType = "DRAW",
                entityId = draw.id,
                plainDetails = "Intento de venta bloqueado automáticamente (Hora Servidor): '${draw.name}' superó la hora límite ${draw.cutoffTime}."
            )
            return Result.failure(IllegalStateException("Bloqueo Automático por Hora Límite del Servidor: El sorteo '${draw.name}' (cierre ${draw.cutoffTime}) superó la hora oficial permitida y ya no admite ventas."))
        }
        val tenantBooths = dao.observeBoothsByTenant(seller.tenantId).first()
        val assignedBooth = tenantBooths.firstOrNull {
            booth != null && it.id == booth.id && it.assignedSellerId == seller.id
        } ?: tenantBooths.firstOrNull { it.assignedSellerId == seller.id && !it.isSuspended }
            ?: tenantBooths.firstOrNull { it.assignedSellerId == seller.id }

        if (assignedBooth == null) {
            recordAudit(
                actor = seller,
                tenantId = seller.tenantId,
                action = "POS_SALE_BLOCKED_UNASSIGNED_BOOTH",
                entityType = "USER",
                entityId = seller.id,
                plainDetails = "Acceso a venta denegado: ${seller.fullName} (${seller.roleEnum.labelEs}) intentó vender en '${draw.name}' sin tener un puesto asignado."
            )
            return Result.failure(
                IllegalStateException("Acceso denegado: No tienes un puesto asignado. Contacta a tu Administrador para que te asigne un puesto y habilitar las ventas.")
            )
        }
        if (assignedBooth.isSuspended) {
            return Result.failure(IllegalStateException("El puesto '${assignedBooth.name}' se encuentra suspendido."))
        }
        if (assignedBooth.permittedDrawIds.isNotEmpty() && draw.id !in assignedBooth.permittedDrawIds) {
            return Result.failure(IllegalStateException("El puesto '${assignedBooth.name}' no está autorizado para vender en '${draw.name}'."))
        }
        if (cart.isEmpty()) {
            return Result.failure(IllegalArgumentException("Agregue al menos un número al boleto."))
        }

        val rulesMap = dao.observeNumberRulesByTenant(draw.tenantId).first()
            .filter { it.drawId == draw.id }
            .associateBy { it.number }

        val existingTickets = dao.observeTicketsByTenant(draw.tenantId).first()
            .filter {
                it.drawId == draw.id &&
                    !it.isVoided &&
                    DailyDrawRegistryBuilder.dayKeyOf(it.createdAt, timeZone) == effectiveDateKey
            }

        // P0 CRITICAL PROFITABILITY ENGINE: Exact Restricted Numbers Rules (0)-(5) & Permitted-First Order
        val regime = assignedBooth.salesRegimeEnum
        if (regime == SalesRegime.CONDITIONAL) {
            val validation = RestrictedNumberValidator.validateCart(cart, rulesMap)
            if (!validation.isValid) {
                return Result.failure(IllegalStateException(validation.message))
            }
        }

        // Per-Buyer Restricted Number Limit check (applies only when booth regime is CONDITIONAL, independent of macro draw config)
        if (customer != null && regime == SalesRegime.CONDITIONAL) {
            val cartRestrictedAmt = cart.filter { rulesMap[it.number]?.isRestricted == true }.sumOf { it.amount }
            if (cartRestrictedAmt > 0.0) {
                val buyerPrevRestricted = existingTickets
                    .filter { it.customerId == customer.id && rulesMap[it.number]?.isRestricted == true }
                    .sumOf { it.amount }
                if (buyerPrevRestricted + cartRestrictedAmt > draw.maxRestrictedPerBuyer) {
                    return Result.failure(
                        IllegalStateException(
                            "Límite por comprador (${customer.uniqueCode}) en números restringidos excedido (${"%.2f".format(buyerPrevRestricted + cartRestrictedAmt)} / ${"%.2f".format(draw.maxRestrictedPerBuyer)})."
                        )
                    )
                }
            }
        }

        // Loyalty free ticket eligibility check
        if (useLoyaltyFreeTicket) {
            if (customer == null) {
                return Result.failure(IllegalArgumentException("Seleccione un cliente registrado para canjear puntos por boleto gratis."))
            }
            if (customer.loyaltyPoints < sysPrefs.loyaltyRedeemThreshold) {
                return Result.failure(
                    IllegalStateException("Puntos insuficientes (${customer.loyaltyPoints}/${sysPrefs.loyaltyRedeemThreshold} pts requeridos).")
                )
            }
        }

        // Official System Currency: Córdobas (C$ / NIO) exclusively (zero USD/FX conversion)
        val officialCurrency = CurrencyCode.NIO
        val volumeByNumber = existingTickets.groupBy { it.number }.mapValues { e ->
            e.value.sumOf { it.amount }
        }.toMutableMap()

        if (regime != SalesRegime.FREE_UNLIMITED) {
            val ticketAmountByNumber = mutableMapOf<String, Double>()

            for (line in cart) {
                val projected = (volumeByNumber[line.number] ?: 0.0) + line.amount
                // 1. Per-number limit in a SINGLE ticket (Límite de venta por número en un solo boleto; NO límite acumulado de matriz)
                val ticketNumTotal = (ticketAmountByNumber[line.number] ?: 0.0) + line.amount
                if (ticketNumTotal > assignedBooth.salesLimit + 0.0001) {
                    return Result.failure(
                        IllegalStateException(
                            "Límite de venta por número en un solo boleto excedido en '${assignedBooth.name}' para el Nº ${line.number} (C$ ${"%.2f".format(ticketNumTotal)} / máx. C$ ${"%.2f".format(assignedBooth.salesLimit)} por boleto)."
                        )
                    )
                }
                ticketAmountByNumber[line.number] = ticketNumTotal

                // 2. Optional explicit per-number custom override if configured in optical matrix
                val customCap = rulesMap[line.number]?.customCap
                if (customCap != null && customCap > 0.0 && projected > customCap) {
                    return Result.failure(
                        IllegalStateException("Tope manual excedido para el Nº ${line.number}: acumulado C$ ${"%.2f".format(projected)} supera C$ ${"%.2f".format(customCap)}.")
                    )
                }
                volumeByNumber[line.number] = projected
            }

            // 3. Per-draw local PRIZE cap assigned to this booth (Tope de Premio Local por sorteo en el puesto,
            //    definido como tope de premio total equivalente = venta del número en el puesto × premio equivalente (x), NO venta total)
            val localDrawPrizeCap = assignedBooth.localSalesCapForDraw(draw.id)
            val boothVolumeByNumber = mutableMapOf<String, Double>()
            existingTickets.filter { it.boothId == assignedBooth.id }.forEach { t ->
                boothVolumeByNumber[t.number] = (boothVolumeByNumber[t.number] ?: 0.0) + t.amount
            }
            for (line in cart) {
                boothVolumeByNumber[line.number] = (boothVolumeByNumber[line.number] ?: 0.0) + line.amount
            }
            val offendingLocalPrize = cart.map { it.number }.distinct()
                .map { num -> num to ((boothVolumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
                .firstOrNull { (_, projectedBoothEqPrize) -> projectedBoothEqPrize > localDrawPrizeCap + 0.0001 }
            if (offendingLocalPrize != null) {
                val (badNum, projectedBoothEqPrize) = offendingLocalPrize
                val maxLocalSalePerNum = localDrawPrizeCap / draw.payoutMultiplier.coerceAtLeast(1.0)
                return Result.failure(
                    IllegalStateException(
                        "Tope de premio local del sorteo '${draw.name}' en el puesto '${assignedBooth.name}' excedido para el Nº $badNum: premio equivalente C$ ${"%.2f".format(projectedBoothEqPrize)} supera el tope local de C$ ${"%.2f".format(localDrawPrizeCap)} (venta máx. C$ ${"%.2f".format(maxLocalSalePerNum)} por número a ${draw.payoutMultiplier.toInt()}x)."
                    )
                )
            }
        } else {
            for (line in cart) {
                volumeByNumber[line.number] = (volumeByNumber[line.number] ?: 0.0) + line.amount
            }
        }

        // System-Wide Draw Risk Control per Shift:
        // maxTotalRiskCap = Valor total de pérdida máxima permitida por sorteo diario =
        // Máximo de premio equivalente permitido por cada número del sorteo (NO por el total de ventas).
        val offendingEntry = cart.map { it.number }.distinct()
            .map { num -> num to ((volumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
            .firstOrNull { (_, projectedEqPrize) -> projectedEqPrize > draw.maxTotalRiskCap + 0.0001 }
        if (offendingEntry != null) {
            val (badNum, projectedEqPrize) = offendingEntry
            val maxSalePerNumber = draw.maxTotalRiskCap / draw.payoutMultiplier.coerceAtLeast(1.0)
            return Result.failure(
                IllegalStateException(
                    "Tope de pérdida/premio equivalente excedido en '${draw.name}' para el Nº $badNum: premio equivalente acumulado C$ ${"%.2f".format(projectedEqPrize)} supera el tope máximo de C$ ${"%.2f".format(draw.maxTotalRiskCap)} (venta máx. C$ ${"%.2f".format(maxSalePerNumber)} por número a ${draw.payoutMultiplier.toInt()}x)."
                )
            )
        }
        val cappedNumbers = cart.map { it.number }.distinct()
            .map { num -> num to ((volumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
            .filter { (_, eqPrize) -> eqPrize >= draw.maxTotalRiskCap - 0.0001 }

        val activePromos = allPromotions.first()
            .filter { it.targetBoothId == assignedBooth.id && it.isActive && it.sellerPrintEnabled }
            .map { it.title }

        val physicalPrint = sysPrefs.globalPhysicalPrintEnabled && assignedBooth.physicalPrintEnabled
        val folioUuid = UUID.randomUUID().toString()
        val totalAmount = cart.sumOf { it.amount }
        val qrCode = SecurityConstants.generateQrVerificationCode(folioUuid, draw.id, cart.first().number, totalAmount)
        val royaltyCode = if (activePromos.isNotEmpty() || totalAmount >= 50.0) {
            "REG-${SecurityConstants.sha256Hex("$folioUuid|$totalAmount").take(6).uppercase()}"
        } else ""

        val resolvedPlainName = when {
            customer != null -> cryptoVault.decrypt(customer.nameEnc)
            customerName.isNotBlank() -> customerName.trim()
            else -> "Venta Anónima"
        }
        val resolvedPlainPhone = when {
            customer != null -> cryptoVault.decrypt(customer.phoneEnc)
            else -> customerPhone.trim()
        }
        val encCustomer = customer?.nameEnc ?: cryptoVault.encrypt(resolvedPlainName)
        val encPhone = customer?.phoneEnc ?: cryptoVault.encrypt(resolvedPlainPhone)
        val now = System.currentTimeMillis()

        val entities = cart.map { line ->
            TicketSaleEntity(
                ticketFolioUuid = folioUuid,
                tenantId = draw.tenantId,
                drawId = draw.id,
                boothId = assignedBooth.id,
                boothCode = assignedBooth.displayBoothCode,
                boothName = assignedBooth.name,
                sellerId = seller.id,
                customerId = customer?.id,
                customerCode = customer?.uniqueCode ?: "",
                customerNameEnc = encCustomer,
                customerPhoneEnc = encPhone,
                number = line.number,
                amount = line.amount,
                currency = officialCurrency.name,
                paymentMethod = paymentMethod.name,
                qrCodeHash = qrCode,
                physicalPrinted = physicalPrint,
                shiftState = ShiftAccountingState.ACTIVE_TRANSIT.name,
                isOfflineQueued = seller.isOfflineMode,
                royaltyCode = royaltyCode,
                isLoyaltyFreeTicket = useLoyaltyFreeTicket,
                createdAt = effectiveSaleMillis
            )
        }
        dao.insertTickets(entities)

        // Update Customer Loyalty Points & Referral Bonus
        if (customer != null) {
            val nextPoints = if (useLoyaltyFreeTicket) {
                (customer.loyaltyPoints - sysPrefs.loyaltyRedeemThreshold).coerceAtLeast(0)
            } else {
                customer.loyaltyPoints + sysPrefs.loyaltyPointsPerTicket
            }
            dao.updateCustomer(
                customer.copy(
                    loyaltyPoints = nextPoints,
                    totalSpent = customer.totalSpent + (if (useLoyaltyFreeTicket) 0.0 else totalAmount)
                )
            )
            // First qualifying purchase awards referral bonus to referrer
            if (customer.referredByCode.isNotBlank() && customer.totalSpent <= 0.01 && !useLoyaltyFreeTicket) {
                val referrer = dao.getCustomerByReferralCode(customer.referredByCode)
                if (referrer != null) {
                    dao.updateCustomer(referrer.copy(loyaltyPoints = referrer.loyaltyPoints + 20))
                }
            }
        }

        // Alert Owner & Management when any individual number reaches 100% of the shift's max equivalent prize loss cap
        // (Only that number is capped at 100%; other numbers with equivalent prize below maxTotalRiskCap remain open)
        if (cappedNumbers.isNotEmpty()) {
            val (hitNum, hitEqPrize) = cappedNumbers.maxBy { it.second }
            dao.insertFraudAlert(
                FraudAnomalyAlertEntity(
                    tenantId = draw.tenantId,
                    boothId = assignedBooth.id,
                    sellerId = seller.id,
                    severity = "CRITICAL",
                    category = "RISK_CAP",
                    message = "Nº $hitNum alcanzó el 100% del tope de premio equivalente (C$ ${"%.2f".format(hitEqPrize)} / C$ ${"%.2f".format(draw.maxTotalRiskCap)}) en ${draw.name}. Ventas adicionales en Nº $hitNum bloqueadas."
                )
            )
            recordAudit(
                actor = seller,
                tenantId = draw.tenantId,
                action = "NUMBER_EQUIVALENT_PRIZE_CAP_REACHED",
                entityType = "DRAW",
                entityId = draw.id,
                plainDetails = "ALERTA CRÍTICA: Nº $hitNum alcanzó el tope de premio equivalente/pérdida máxima (C$ ${"%.2f".format(hitEqPrize)} / C$ ${"%.2f".format(draw.maxTotalRiskCap)}) en '${draw.name}'."
            )
        }

        // Automated Cash Holding Threshold Check for Supervising Administrator
        if (paymentMethod == PaymentMethod.CASH && !useLoyaltyFreeTicket) {
            val supervisingAdmin = dao.getUserById(assignedBooth.adminId)
            if (supervisingAdmin != null) {
                val adminBoothIds = dao.observeBoothsByTenant(draw.tenantId).first()
                    .filter { it.adminId == supervisingAdmin.id }.map { it.id }.toSet()
                val uncollectedCash = dao.observeTicketsByTenant(draw.tenantId).first()
                    .filter { !it.isVoided && it.boothId in adminBoothIds && it.paymentEnum == PaymentMethod.CASH && it.shiftStateEnum != ShiftAccountingState.SETTLED }
                    .sumOf { it.amount }
                if (uncollectedCash >= supervisingAdmin.cashHoldingLimit) {
                    val existingAlert = allFraudAlerts.first().any {
                        !it.isResolved && it.category == "CASH_THRESHOLD" && it.sellerId == supervisingAdmin.id
                    }
                    if (!existingAlert) {
                        dao.insertFraudAlert(
                            FraudAnomalyAlertEntity(
                                tenantId = draw.tenantId,
                                boothId = assignedBooth.id,
                                sellerId = supervisingAdmin.id,
                                severity = "HIGH",
                                category = "CASH_THRESHOLD",
                                message = "Umbral de efectivo excedido para Admin ${supervisingAdmin.fullName}: ${"%.2f".format(uncollectedCash)} / límite ${"%.2f".format(supervisingAdmin.cashHoldingLimit)}. Requerida entrega a Caja."
                            )
                        )
                    }
                }
            }
        }

        recordAudit(
            actor = seller,
            tenantId = draw.tenantId,
            action = "TICKET_SOLD",
            entityType = "TICKET",
            entityId = folioUuid,
            plainDetails = "Venta ${paymentMethod.labelEs} (${currency.symbol}) por ${"%.2f".format(totalAmount)} (${cart.size} líneas) en ${draw.name}. Cliente=${customer?.uniqueCode ?: "Anónimo"}, Canje=$useLoyaltyFreeTicket, Impreso=$physicalPrint"
        )

        return Result.success(
            TicketReceiptResult(
                folioUuid = folioUuid,
                ticketIds = entities.map { it.id },
                raffleName = assignedBooth.raffleName.ifBlank { seller.assignedRaffleName },
                drawName = draw.name,
                boothName = assignedBooth.name,
                boothReceiptIconKey = assignedBooth.receiptIconKey,
                boothCustomLogoUri = assignedBooth.customLogoUri,
                boothIsExternal = assignedBooth.isExternalRental,
                boothExternalCompany = assignedBooth.externalCompanyName,
                sellerName = seller.fullName,
                customerCode = customer?.uniqueCode ?: "",
                customerDisplayName = resolvedPlainName,
                items = cart,
                totalAmount = if (useLoyaltyFreeTicket) 0.0 else totalAmount,
                currency = currency,
                paymentMethod = paymentMethod,
                qrVerificationCode = qrCode,
                physicalPrinted = physicalPrint,
                appliedPromotions = activePromos,
                royaltyCode = royaltyCode,
                isLoyaltyFreeTicket = useLoyaltyFreeTicket,
                reprintCount = 0,
                timestamp = effectiveSaleMillis,
                drawDateKey = effectiveDateKey,
                drawDateDisplay = effectiveDateDisplay
            )
        )
    }

    /**
     * Looks up a previously sold ticket by QR verification code or Folio UUID across all
     * internal users in the database so a seller can replicate the sale in their booth.
     */
    suspend fun lookupInternalTicketByQrOrFolio(
        actor: UserEntity,
        rawQrOrFolio: String
    ): Result<ScannedInternalTicket> {
        if (!actor.roleEnum.isStandardSeller) {
            return Result.failure(IllegalStateException("Solo Vendedores y Rotadores pueden replicar boletos desde POS."))
        }
        val cleanCode = TicketReplicationEvaluator.extractTicketCodeFromQrPayload(rawQrOrFolio)
        if (cleanCode.length < 4) {
            return Result.failure(IllegalArgumentException("Ingrese o escanee un código QR (PR1-...) o Folio válido."))
        }

        val candidates = dao.findTicketsByQrOrFolioCaseInsensitive(cleanCode)
        if (candidates.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("No se encontró ningún boleto en la base de datos con el código '$cleanCode'.")
            )
        }

        // Prioritize exact QR match -> exact Folio match -> first matched folio group
        val exactQrMatch = candidates.filter { it.qrCodeHash.equals(cleanCode, ignoreCase = true) }
        val exactFolioMatch = candidates.filter { it.ticketFolioUuid.equals(cleanCode, ignoreCase = true) }
        val resolvedLines = when {
            exactQrMatch.isNotEmpty() -> {
                val targetFolio = exactQrMatch.first().ticketFolioUuid
                exactQrMatch.filter { it.ticketFolioUuid == targetFolio }
            }
            exactFolioMatch.isNotEmpty() -> exactFolioMatch
            else -> {
                val targetFolio = candidates.first().ticketFolioUuid
                candidates.filter { it.ticketFolioUuid == targetFolio }
            }
        }

        val first = resolvedLines.first()
        val originalSeller = dao.getUserById(first.sellerId)
        val isOriginalInternal = first.tenantId == SecurityConstants.TENANT_INTERNAL &&
            (originalSeller == null || !originalSeller.isExternalRental)

        if (!isOriginalInternal) {
            return Result.failure(
                IllegalStateException("Este boleto no corresponde a un usuario interno y no puede replicarse en operación interna.")
            )
        }
        if (actor.isExternalRental || actor.tenantId != SecurityConstants.TENANT_INTERNAL) {
            return Result.failure(
                IllegalStateException("Normativa Multi-Tenant: Solo los usuarios internos pueden replicar boletos vendidos por usuarios internos.")
            )
        }
        if (resolvedLines.all { it.isVoided }) {
            return Result.failure(
                IllegalStateException("El boleto escaneado (${first.ticketFolioUuid.take(8).uppercase()}) fue anulado y no puede replicarse.")
            )
        }

        val validLines = resolvedLines.filter { !it.isVoided }
        val originalDraw = dao.getDrawById(first.drawId)
        val originalBooth = dao.getBoothById(first.boothId)
        val items = validLines.map { CartLineItem(number = it.number, amount = it.amount) }
        val decryptedCustomer = cryptoVault.decrypt(first.customerNameEnc)
            .takeIf { it.isNotBlank() && it != "[Cifrado E2EE]" }
            ?: "Venta Anónima"

        return Result.success(
            ScannedInternalTicket(
                folioUuid = first.ticketFolioUuid,
                qrCodeHash = first.qrCodeHash,
                tenantId = first.tenantId,
                originalDrawId = first.drawId,
                originalDrawName = originalDraw?.name ?: "Sorteo",
                originalBoothId = first.boothId,
                originalBoothName = originalBooth?.name ?: "Puesto Interno",
                originalSellerId = first.sellerId,
                originalSellerName = originalSeller?.fullName ?: "Usuario Interno",
                originalSellerRoleLabel = originalSeller?.roleEnum?.labelEs ?: "Vendedor",
                originalCustomerName = decryptedCustomer,
                originalPaymentMethod = first.paymentEnum,
                originalCreatedAt = first.createdAt,
                items = items,
                unitTicketTotal = items.sumOf { it.amount }
            )
        )
    }

    /**
     * Backward-compatible overload replicating [sourceTicket] across one or more [targetDraws]
     * on today's server date ([serverNowMillis]).
     */
    @JvmName("executeMultiDrawReplicatedSaleForDraws")
    suspend fun executeMultiDrawReplicatedSale(
        seller: UserEntity,
        booth: BoothEntity?,
        sourceTicket: ScannedInternalTicket,
        targetDraws: List<DrawEntity>,
        paymentMethod: PaymentMethod,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<MultiDrawSaleReceiptResult> {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        return executeMultiDrawReplicatedSale(
            seller = seller,
            booth = booth,
            sourceTicket = sourceTicket,
            targetSelections = targetDraws.map { draw ->
                DrawDateReplicationTarget(
                    draw = draw,
                    targetDateKey = todayKey,
                    targetDateMillis = serverNowMillis
                )
            },
            paymentMethod = paymentMethod,
            customer = customer,
            customerName = customerName,
            customerPhone = customerPhone,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    /**
     * Atomically validates and executes replicating [sourceTicket] across one or more
     * selected (draw, date) combinations, strictly enforcing the seller's booth configuration
     * and global draw caps for every selected draw and date before persisting any sale.
     * Emits one independent sale/invoice (`TicketReceiptResult`) per selected draw and date.
     */
    suspend fun executeMultiDrawReplicatedSale(
        seller: UserEntity,
        booth: BoothEntity?,
        sourceTicket: ScannedInternalTicket,
        targetSelections: List<DrawDateReplicationTarget>,
        paymentMethod: PaymentMethod,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<MultiDrawSaleReceiptResult> {
        val sysPrefs = prefs.preferencesFlow.first()
        if (!seller.roleEnum.isStandardSeller) {
            return Result.failure(IllegalStateException("Normativa POS: La venta de boletos es exclusiva para Vendedores y Rotadores/Suplentes."))
        }
        if (sysPrefs.globalOperationsPaused) {
            return Result.failure(IllegalStateException("Operaciones globales pausadas por el Dueño."))
        }
        val distinctTargets = targetSelections
            .distinctBy { it.selectionKey }
            .sortedWith(
                compareBy<DrawDateReplicationTarget> { it.targetDateKey }
                    .thenBy { it.draw.cutoffTime }
                    .thenBy { it.draw.name }
            )
        if (distinctTargets.isEmpty()) {
            return Result.failure(IllegalArgumentException("Seleccione al menos un sorteo y fecha disponible para replicar la venta."))
        }

        val tenantBooths = dao.observeBoothsByTenant(seller.tenantId).first()
        val assignedBooth = tenantBooths.firstOrNull {
            booth != null && it.id == booth.id && it.assignedSellerId == seller.id
        } ?: tenantBooths.firstOrNull { it.assignedSellerId == seller.id && !it.isSuspended }
            ?: tenantBooths.firstOrNull { it.assignedSellerId == seller.id }
            ?: return Result.failure(
                IllegalStateException("Acceso denegado: No tienes un puesto asignado para replicar ventas.")
            )

        if (assignedBooth.isSuspended) {
            return Result.failure(IllegalStateException("El puesto '${assignedBooth.name}' se encuentra suspendido."))
        }

        val allRules = dao.observeNumberRulesByTenant(seller.tenantId).first()
        val allTickets = dao.observeTicketsByTenant(seller.tenantId).first()
        val dailyRegistry = dao.getDailyDrawRegistryByTenant(seller.tenantId)
        val registryByDrawAndDate = dailyRegistry.associateBy { "${it.drawId}|${it.drawDateKey}" }

        // Phase 1: Upfront validation of ALL selected (draw, date) pairs so we never issue partial tickets on failure
        val evaluatedSelections = mutableListOf<ActiveDrawReplicationCandidate>()
        for (target in distinctTargets) {
            val freshDraw = dao.getDrawById(target.draw.id) ?: target.draw
            val effectiveTargetMillis = TicketReplicationEvaluator.resolveEffectiveSaleTimestampForDate(
                targetDateMillis = target.targetDateMillis,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            val targetKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveTargetMillis, timeZone)
            val eval = TicketReplicationEvaluator.evaluateCandidateDraw(
                draw = freshDraw,
                booth = assignedBooth,
                items = sourceTicket.items,
                rulesForDraw = allRules.filter { it.drawId == freshDraw.id },
                existingActiveTicketsForDraw = allTickets.filter {
                    it.drawId == freshDraw.id &&
                        !it.isVoided &&
                        DailyDrawRegistryBuilder.dayKeyOf(it.createdAt, timeZone) == targetKey
                },
                todayRegistryEntry = registryByDrawAndDate["${freshDraw.id}|$targetKey"],
                serverNowMillis = serverNowMillis,
                globalOperationsPaused = sysPrefs.globalOperationsPaused,
                customer = customer,
                timeZone = timeZone,
                targetDateMillis = effectiveTargetMillis
            )
            if (!eval.isEligible) {
                return Result.failure(
                    IllegalStateException("${freshDraw.name} (${eval.drawDateDisplay}): ${eval.validationMessage}")
                )
            }
            evaluatedSelections.add(eval)
        }

        // Phase 2: Execute each validated (draw, date) sale as a completely independent invoice
        val emittedReceipts = mutableListOf<TicketReceiptResult>()
        for (candidate in evaluatedSelections) {
            val res = executeTicketSale(
                seller = seller,
                draw = candidate.draw,
                booth = assignedBooth,
                cart = candidate.normalizedItems,
                customer = customer,
                customerName = customerName,
                customerPhone = customerPhone,
                paymentMethod = paymentMethod,
                currency = CurrencyCode.NIO,
                useLoyaltyFreeTicket = false,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                targetDrawDateMillis = candidate.targetDateMillis
            )
            val receipt = res.getOrElse { err ->
                return Result.failure(err)
            }
            emittedReceipts.add(receipt)
        }

        val grandTotal = emittedReceipts.sumOf { it.totalAmount }
        val drawDateSummary = emittedReceipts.joinToString(", ") { rec ->
            if (rec.drawDateDisplay.isNotBlank()) "${rec.drawName} (${rec.drawDateDisplay})" else rec.drawName
        }
        val foliosSummary = emittedReceipts.joinToString(", ") { it.folioUuid.take(8).uppercase() }
        val distinctDates = emittedReceipts.mapNotNull { it.drawDateDisplay.takeIf { d -> d.isNotBlank() } }.distinct()
        val dateSummaryDisplay = when {
            distinctDates.isEmpty() -> DailyDrawRegistryBuilder.displayDateOf(serverNowMillis, timeZone)
            distinctDates.size == 1 -> distinctDates.first()
            else -> distinctDates.joinToString(" • ")
        }

        recordAudit(
            actor = seller,
            tenantId = seller.tenantId,
            action = if (emittedReceipts.size > 1) "TICKET_REPLICATED_QR_MULTI_DRAW" else "TICKET_REPLICATED_QR",
            entityType = "TICKET",
            entityId = sourceTicket.folioUuid,
            plainDetails = "Boleto QR ${sourceTicket.qrCodeHash} (orig. ${sourceTicket.originalSellerName}) replicado en ${emittedReceipts.size} factura(s) independiente(s) [$drawDateSummary] • Total cobrado C$ ${"%.2f".format(grandTotal)} (${paymentMethod.labelEs}) • #Fac emitidos: $foliosSummary"
        )

        return Result.success(
            MultiDrawSaleReceiptResult(
                sourceFolioUuid = sourceTicket.folioUuid,
                sourceQrCode = sourceTicket.qrCodeHash,
                receipts = emittedReceipts,
                grandTotalCharged = grandTotal,
                dateDisplay = dateSummaryDisplay,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    // --- 8. Cashier, Córdobas (C$) Handovers & Capital Banca ---
    suspend fun submitCashHandover(
        actor: UserEntity,
        type: HandoverType,
        currency: CurrencyCode = CurrencyCode.NIO,
        grossAmount: Double,
        boothDeductions: Double,
        substituteExpenses: Double,
        supplyUtilityDeductions: Double,
        pendingPrizesAmount: Double = 0.0,
        pendingPrizesTicketCount: Int = 0,
        notes: String
    ): Result<Unit> {
        val officialCurrency = CurrencyCode.NIO
        val safeGross = grossAmount.coerceAtLeast(0.0)
        val safePendingPrizes = if (type == HandoverType.ADMIN_TO_CASHIER) pendingPrizesAmount.coerceAtLeast(0.0) else 0.0
        var resolvedPendingTickets = if (type == HandoverType.ADMIN_TO_CASHIER) pendingPrizesTicketCount.coerceAtLeast(0) else 0

        if (safeGross + safePendingPrizes <= 0.0) {
            return Result.failure(IllegalArgumentException("Ingrese un monto válido mayor a 0."))
        }

        val now = System.currentTimeMillis()
        if (type == HandoverType.ADMIN_TO_CASHIER) {
            val tenantBooths = dao.observeBoothsByTenant(actor.tenantId).first()
            val tenantTickets = dao.observeTicketsByTenant(actor.tenantId).first()
            val tenantDraws = dao.observeDrawsByTenant(actor.tenantId).first()
            val tenantDailyReg = dao.getDailyDrawRegistryByTenant(actor.tenantId)
            val tenantFinished = dao.getFinishedDrawRecordsByTenant(actor.tenantId)
            val allHandoversSnapshot = dao.observeAllHandovers().first().filter { it.tenantId == actor.tenantId }
            val pendingEval = SellerWinnersSearchEngine.evaluatePendingPrizesForHandover(
                booths = tenantBooths,
                tickets = tenantTickets,
                draws = tenantDraws,
                dailyRegistry = tenantDailyReg,
                finishedRecords = tenantFinished,
                existingHandovers = allHandoversSnapshot,
                actorRole = actor.roleEnum,
                actorUserId = actor.id,
                serverNowMillis = now
            )
            if (pendingEval.remainingPendingPrizesToDeliver > 0.01 &&
                safePendingPrizes + 0.01 < pendingEval.remainingPendingPrizesToDeliver
            ) {
                return Result.failure(
                    IllegalStateException(
                        "Normativa: Existen C$ ${"%.2f".format(pendingEval.remainingPendingPrizesToDeliver)} en premios Pendientes de Pago (${pendingEval.totalPendingTicketsCount} boleto(s)). Debe requerir este total y entregarlo a Caja junto con la recaudación de los puestos."
                    )
                )
            }
            if (resolvedPendingTickets == 0 && safePendingPrizes > 0.0) {
                resolvedPendingTickets = pendingEval.totalPendingTicketsCount
            }
        }

        val netCollection = (safeGross - boothDeductions - substituteExpenses - supplyUtilityDeductions).coerceAtLeast(0.0)
        val net = netCollection + safePendingPrizes
        val toRole = when (type) {
            HandoverType.ADMIN_TO_CASHIER -> UserRole.CASHIER.name
            HandoverType.CASHIER_TO_HR -> UserRole.HR.name
            HandoverType.MGMT_TO_OWNER -> UserRole.OWNER.name
            HandoverType.OWNER_CAPITAL_ALLOCATION -> UserRole.MANAGEMENT.name
            HandoverType.PETTY_CASH_ALLOCATION -> UserRole.CASHIER.name
        }
        val initialStatus = if (type == HandoverType.OWNER_CAPITAL_ALLOCATION) ApprovalStatus.APPROVED else ApprovalStatus.LOCKED_PENDING
        val sigHash = SecurityConstants.sha256Hex("${actor.id}|${type.name}|$net|$safePendingPrizes|${officialCurrency.name}|$now").take(14).uppercase()
        val handover = CashHandoverEntity(
            tenantId = actor.tenantId,
            fromUserId = actor.id,
            fromUserName = actor.fullName,
            toRole = toRole,
            type = type.name,
            currency = officialCurrency.name,
            exchangeRateApplied = 1.0,
            grossAmount = safeGross,
            boothDeductions = boothDeductions,
            substituteExpenses = substituteExpenses,
            supplyUtilityDeductions = supplyUtilityDeductions,
            pendingPrizesAmount = safePendingPrizes,
            pendingPrizesTicketCount = resolvedPendingTickets,
            netAmount = net,
            notesEnc = cryptoVault.encrypt(notes),
            digitalSignatureHash = sigHash,
            status = initialStatus.name,
            approvedByUserId = if (initialStatus == ApprovalStatus.APPROVED) actor.id else null,
            createdAt = now
        )
        dao.insertHandover(handover)

        if (type == HandoverType.ADMIN_TO_CASHIER) {
            dao.settleClosedReceivables(actor.tenantId)
            dao.markSubstituteExpensesClaimed(actor.tenantId)
            syncFinishedDrawSnapshots(
                tenantId = actor.tenantId,
                serverNowMillis = now,
                actor = actor
            )
            if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                dao.markFinishedDrawRecordsCollectedForAdmin(actor.tenantId, actor.id)
            } else {
                dao.markFinishedDrawRecordsCollectedForTenant(actor.tenantId)
            }
        } else if (type == HandoverType.MGMT_TO_OWNER) {
            dao.markCashierExpensesDeducted(actor.tenantId)
        } else if (type == HandoverType.OWNER_CAPITAL_ALLOCATION) {
            prefs.updateCapitalBanca(safeGross)
        }

        val pendingAuditPart = if (safePendingPrizes > 0.0) {
            ", PremiosPendientesCaja=C$ ${"%.2f".format(safePendingPrizes)} ($resolvedPendingTickets bol.)"
        } else ""
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "CASH_HANDOVER_CREATED",
            entityType = "HANDOVER",
            entityId = handover.id,
            plainDetails = "${type.labelEs} (${officialCurrency.symbol}): Recaudación=$safeGross, DedPuesto=$boothDeductions, ViátSupl=$substituteExpenses, Sum/Serv=$supplyUtilityDeductions$pendingAuditPart, TotalEntregado=$net, Firma=$sigHash"
        )
        return Result.success(Unit)
    }

    suspend fun approveOrRejectHandover(
        actor: UserEntity,
        handover: CashHandoverEntity,
        approve: Boolean
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive && !(handover.typeEnum == HandoverType.ADMIN_TO_CASHIER && actor.roleEnum == UserRole.CASHIER)) {
            return Result.failure(IllegalStateException("Requiere firma digital de Gerencia, Dueño o Caja autorizada."))
        }
        val newStatus = if (approve) ApprovalStatus.APPROVED else ApprovalStatus.REJECTED
        dao.updateHandover(handover.copy(status = newStatus.name, approvedByUserId = actor.id))

        if (approve && handover.typeEnum == HandoverType.MGMT_TO_OWNER) {
            // Automatically deduct periodic fund handover from Capital Banca
            prefs.adjustCapitalBanca(-handover.netAmount)
        }
        val pendingSummary = if (handover.pendingPrizesAmount > 0.0) {
            " (incluye Premios Pendientes de Pago C$ ${"%.2f".format(handover.pendingPrizesAmount)} • ${handover.pendingPrizesTicketCount} bol.)"
        } else ""
        recordAudit(
            actor = actor,
            tenantId = handover.tenantId,
            action = if (approve) "HANDOVER_APPROVED_SWIPE" else "HANDOVER_REJECTED_SWIPE",
            entityType = "HANDOVER",
            entityId = handover.id,
            plainDetails = "${handover.typeEnum.labelEs} por C$ ${"%.2f".format(handover.netAmount)}$pendingSummary -> ${newStatus.labelEs}"
        )
        return Result.success(Unit)
    }

    // --- 9. HR: Substitute Shifts, Internal Loans & Detailed Payroll Receipts ---
    suspend fun recordSubstituteShift(
        actor: UserEntity,
        rotator: UserEntity,
        absentSeller: UserEntity,
        booth: BoothEntity?,
        shiftIndex: Int, // 1, 2, 3
        durationMinutes: Int,
        foodExpense: Double,
        viaticosExpense: Double,
        transportExpense: Double
    ): Result<Unit> {
        if (actor.roleEnum !in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.ADMINISTRATOR, UserRole.HR)) {
            return Result.failure(IllegalStateException("Sin permisos para asignar suplencias."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR) {
            val ownsRotator = rotator.administratorId == actor.id || rotator.createdByUserId == actor.id
            val ownsSeller = absentSeller.administratorId == actor.id || absentSeller.createdByUserId == actor.id
            if (!ownsRotator || !ownsSeller) {
                return Result.failure(
                    IllegalStateException("Normativa: Un Administrador solo puede asignar suplencias entre Vendedores y Rotadores registrados bajo su propio ID.")
                )
            }
        }
        val (shiftLabel, shiftWage) = when (shiftIndex) {
            1 -> "Sorteo 1 (Mañana)" to absentSeller.shift1Wage
            2 -> "Sorteo 2 (Tarde)" to absentSeller.shift2Wage
            else -> "Sorteo 3 (Noche)" to absentSeller.shift3Wage
        }
        val record = SubstituteShiftEntity(
            tenantId = actor.tenantId,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            absentSellerId = absentSeller.id,
            absentSellerName = absentSeller.fullName,
            boothId = booth?.id ?: "general",
            boothName = booth?.name ?: "Puesto General",
            shiftName = shiftLabel,
            shiftWageAmount = shiftWage,
            durationMinutes = durationMinutes.coerceIn(30, 720),
            foodExpense = foodExpense.coerceAtLeast(0.0),
            viaticosExpense = viaticosExpense.coerceAtLeast(0.0),
            transportExpense = transportExpense.coerceAtLeast(0.0),
            expensesClaimedInCashier = false
        )
        dao.insertSubstituteShift(record)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "SUBSTITUTE_SHIFT_ASSIGNED",
            entityType = "SUBSTITUTE_SHIFT",
            entityId = record.id,
            plainDetails = "Suplente ${rotator.fullName} cubrió $shiftLabel de ${absentSeller.fullName} (C$ $shiftWage transferidos). Gastos Caja (no salario): C$ ${record.totalLogisticalExpenses}"
        )
        return Result.success(Unit)
    }

    suspend fun requestInternalLoan(
        actor: UserEntity,
        employee: UserEntity,
        principal: Double,
        interestRatePct: Double,
        installments: Int
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador tiene facultad exclusiva para generar préstamos internos a sus vendedores/suplentes vinculados.")
            )
        }
        val isLinkedToAdmin = employee.roleEnum.isStandardSeller &&
            (employee.administratorId == actor.id || employee.createdByUserId == actor.id)
        if (!isLinkedToAdmin) {
            return Result.failure(
                IllegalStateException("Normativa: Solo puede generar préstamos a Vendedores o Rotadores/Suplentes registrados bajo su ID de Administrador.")
            )
        }
        val reserve = prefs.preferencesFlow.first().benefitsReserveBalance
        if (principal <= 0.0 || principal > reserve) {
            return Result.failure(
                IllegalStateException("Liquidez insuficiente en Caja de Prestaciones y Beneficios (Disponible: C$ ${"%.2f".format(reserve)}).")
            )
        }
        val safeInst = installments.coerceIn(1, 24)
        val totalInterest = principal * (interestRatePct / 100.0)
        val loan = InternalLoanEntity(
            tenantId = employee.tenantId,
            administratorId = actor.id,
            employeeId = employee.id,
            employeeName = employee.fullName,
            principalAmount = principal,
            interestRatePct = interestRatePct,
            totalInstallments = safeInst,
            remainingBalance = principal + totalInterest,
            installmentCapital = principal / safeInst,
            installmentInterest = totalInterest / safeInst,
            status = ApprovalStatus.LOCKED_PENDING.name
        )
        dao.insertInternalLoan(loan)
        recordAudit(
            actor = actor,
            tenantId = employee.tenantId,
            action = "INTERNAL_LOAN_REQUESTED",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "Préstamo interno de C$ $principal al ${interestRatePct}% ($safeInst cuotas) generado por Admin ${actor.id.take(8)} para ${employee.fullName}."
        )
        return Result.success(Unit)
    }

    suspend fun approveInternalLoan(actor: UserEntity, loan: InternalLoanEntity, approve: Boolean): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || loan.administratorId != actor.id) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador vinculado tiene facultad exclusiva para gestionar y desembolsar préstamos de sus usuarios.")
            )
        }
        if (loan.statusEnum != ApprovalStatus.LOCKED_PENDING) {
            return Result.failure(IllegalStateException("Este préstamo ya fue procesado (${loan.statusEnum.labelEs})."))
        }
        if (approve) {
            val reserve = prefs.preferencesFlow.first().benefitsReserveBalance
            if (loan.principalAmount > reserve) {
                return Result.failure(IllegalStateException("Liquidez insuficiente en Caja de Prestaciones y Beneficios."))
            }
            prefs.adjustBenefitsReserve(-loan.principalAmount)
        }
        dao.updateInternalLoan(
            loan.copy(
                status = if (approve) ApprovalStatus.APPROVED.name else ApprovalStatus.REJECTED.name,
                approvedByUserId = actor.id
            )
        )
        recordAudit(
            actor = actor,
            tenantId = loan.tenantId,
            action = if (approve) "INTERNAL_LOAN_DISBURSED" else "INTERNAL_LOAN_CANCELLED",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "Préstamo ${loan.employeeName} por C$ ${"%.2f".format(loan.principalAmount)} gestionado por Admin ${actor.id.take(8)} -> ${if (approve) "DESEMBOLSADO" else "CANCELADO"}"
        )
        return Result.success(Unit)
    }

    suspend fun updateLoanTermsByAdmin(
        actor: UserEntity,
        loan: InternalLoanEntity,
        newInterestRatePct: Double,
        newInstallments: Int
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || loan.administratorId != actor.id) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador vinculado puede modificar los términos del préstamo de sus usuarios.")
            )
        }
        if (loan.statusEnum != ApprovalStatus.LOCKED_PENDING) {
            return Result.failure(IllegalStateException("Solo se pueden ajustar cuotas/interés antes del desembolso."))
        }
        val safeInst = newInstallments.coerceIn(1, 24)
        val safeRate = newInterestRatePct.coerceIn(0.0, 50.0)
        val totalInterest = loan.principalAmount * (safeRate / 100.0)
        val updated = loan.copy(
            interestRatePct = safeRate,
            totalInstallments = safeInst,
            remainingBalance = loan.principalAmount + totalInterest,
            installmentCapital = loan.principalAmount / safeInst,
            installmentInterest = totalInterest / safeInst
        )
        dao.updateInternalLoan(updated)
        recordAudit(
            actor = actor,
            tenantId = loan.tenantId,
            action = "INTERNAL_LOAN_TERMS_UPDATED",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "Admin ${actor.id.take(8)} ajustó préstamo de ${loan.employeeName}: interés ${loan.interestRatePct}% -> ${safeRate}%, cuotas ${loan.totalInstallments} -> $safeInst."
        )
        return Result.success(Unit)
    }

    suspend fun recordLoanRepaymentByAdmin(
        actor: UserEntity,
        loan: InternalLoanEntity,
        paymentAmount: Double
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || loan.administratorId != actor.id) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador vinculado puede registrar abonos y gestionar préstamos de sus usuarios.")
            )
        }
        if (loan.statusEnum != ApprovalStatus.APPROVED) {
            return Result.failure(IllegalStateException("Solo se pueden registrar abonos sobre préstamos activos desembolsados."))
        }
        if (loan.remainingBalance <= 0.01) {
            return Result.failure(IllegalStateException("Este préstamo ya se encuentra saldado por completo."))
        }
        val applied = paymentAmount.coerceIn(0.0, loan.remainingBalance)
        if (applied <= 0.0) {
            return Result.failure(IllegalArgumentException("Ingrese un monto de abono válido mayor a C$ 0."))
        }
        val newBalance = (loan.remainingBalance - applied).coerceAtLeast(0.0)
        dao.updateInternalLoan(loan.copy(remainingBalance = newBalance))
        prefs.adjustBenefitsReserve(applied)
        recordAudit(
            actor = actor,
            tenantId = loan.tenantId,
            action = "INTERNAL_LOAN_REPAYMENT",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "Admin ${actor.id.take(8)} registró abono de C$ ${"%.2f".format(applied)} al préstamo de ${loan.employeeName}. Saldo restante: C$ ${"%.2f".format(newBalance)}."
        )
        return Result.success(Unit)
    }

    suspend fun generatePayrollReceipt(
        actor: UserEntity,
        employee: UserEntity,
        periodLabel: String,
        daysWorked: Int
    ): Result<PayrollReceiptEntity> {
        val scopeKey = "${periodLabel.trim().lowercase()}_${employee.id}"
        if (dao.countSettledPayrollForScope(employee.id, scopeKey) > 0) {
            return Result.failure(
                IllegalStateException("Prevención de cobros duplicados: El periodo '$periodLabel' ya está LIQUIDADO y bloqueado para ${employee.fullName}.")
            )
        }

        val tickets = dao.observeTicketsByTenant(employee.tenantId).first().filter { !it.isVoided }
        val shifts = allSubstituteShifts.first().filter { it.tenantId == employee.tenantId }
        val activeLoans = allInternalLoans.first().filter {
            it.employeeId == employee.id && it.status == ApprovalStatus.APPROVED.name && it.remainingBalance > 0.01
        }

        val sellerSales = tickets.filter { it.sellerId == employee.id }.sumOf { it.amount }
        val adminBoothIds = dao.observeBoothsByTenant(employee.tenantId).first().filter { it.adminId == employee.id }.map { it.id }.toSet()
        val adminSales = tickets.filter { it.boothId in adminBoothIds }.sumOf { it.amount }

        val commissions = if (employee.compEnum == CompensationType.PERCENTAGE) {
            when (employee.roleEnum) {
                UserRole.SELLER, UserRole.ROTATOR -> sellerSales * (employee.commissionPct / 100.0)
                UserRole.ADMINISTRATOR -> adminSales * (employee.commissionPct / 100.0)
                else -> 0.0
            }
        } else 0.0

        val baseSalary = if (employee.compEnum == CompensationType.FIXED) {
            employee.dailyWage * daysWorked
        } else 0.0

        val shiftDeductions = shifts.filter { it.absentSellerId == employee.id }.sumOf { it.shiftWageAmount }
        val substituteCredits = shifts.filter { it.rotatorId == employee.id }.sumOf { it.shiftWageAmount }
        val goalBonus = if (employee.compEnum == CompensationType.FIXED && (sellerSales >= employee.salesGoalTarget || daysWorked >= 6)) employee.goalBonusAmount else 0.0

        val grossEarned = (baseSalary + commissions + substituteCredits + goalBonus - shiftDeductions).coerceAtLeast(0.0)
        // Statutory reserve provisions accumulated into Caja de Prestaciones y Beneficios
        val vacationAccrual = grossEarned * 0.0416
        val aguinaldoAccrual = grossEarned * 0.0833
        val severanceAccrual = grossEarned * 0.0533

        val loanCapDed = activeLoans.sumOf { it.installmentCapital.coerceAtMost(it.remainingBalance) }
        val loanIntDed = activeLoans.sumOf { it.installmentInterest }

        val netPayable = (grossEarned - loanCapDed - loanIntDed).coerceAtLeast(0.0)
        val paidBy = if (employee.roleEnum.isStandardSeller) UserRole.ADMINISTRATOR.name else UserRole.CASHIER.name

        val receipt = PayrollReceiptEntity(
            tenantId = employee.tenantId,
            employeeId = employee.id,
            employeeName = employee.fullName,
            employeeRole = employee.role,
            paidByRole = paidBy,
            periodLabel = periodLabel.trim(),
            drawScopeKey = scopeKey,
            daysWorked = daysWorked,
            baseSalary = baseSalary,
            commissions = commissions,
            shiftDeductions = shiftDeductions,
            substituteCredits = substituteCredits,
            holidayAndBonus = goalBonus,
            vacationAccrual = vacationAccrual,
            aguinaldoAccrual = aguinaldoAccrual,
            severanceAccrual = severanceAccrual,
            loanCapitalDeduction = loanCapDed,
            loanInterestDeduction = loanIntDed,
            netPayable = netPayable,
            status = PayrollStatus.PENDING_APPROVAL.name
        )
        dao.insertPayrollReceipt(receipt)

        // Segregate statutory accruals into Benefits Reserve Fund
        prefs.adjustBenefitsReserve(vacationAccrual + aguinaldoAccrual + severanceAccrual)

        recordAudit(
            actor = actor,
            tenantId = employee.tenantId,
            action = "PAYROLL_RECEIPT_GENERATED",
            entityType = "PAYROLL",
            entityId = receipt.id,
            plainDetails = "Recibo detallado RRHH para ${employee.fullName} ($periodLabel): Neto C$ ${"%.2f".format(netPayable)}, Pagador=$paidBy"
        )
        return Result.success(receipt)
    }

    suspend fun approvePayrollReceipt(actor: UserEntity, receipt: PayrollReceiptEntity): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Se requiere revisión y aprobación digital de Gerencia o Dueño antes del pago."))
        }
        if (receipt.statusEnum == PayrollStatus.LIQUIDADO) {
            return Result.failure(IllegalStateException("Este recibo ya fue liquidado."))
        }
        dao.updatePayrollReceipt(receipt.copy(status = PayrollStatus.APPROVED.name, approvedByUserId = actor.id))
        recordAudit(
            actor = actor,
            tenantId = receipt.tenantId,
            action = "PAYROLL_APPROVED_MGMT",
            entityType = "PAYROLL",
            entityId = receipt.id,
            plainDetails = "Recibo ${receipt.employeeName} (${receipt.periodLabel}) aprobado para ejecución por ${receipt.paidByRole}."
        )
        return Result.success(Unit)
    }

    suspend fun executePayrollDisbursement(actor: UserEntity, receipt: PayrollReceiptEntity): Result<Unit> {
        if (receipt.statusEnum == PayrollStatus.LIQUIDADO) {
            return Result.failure(IllegalStateException("Bloqueo anti-duplicado: Esta comisión/nómina ya se encuentra LIQUIDADA."))
        }
        if (receipt.statusEnum != PayrollStatus.APPROVED) {
            return Result.failure(IllegalStateException("Requiere aprobación previa de Gerencia o Dueño."))
        }
        val expectedPayer = receipt.paidByRole
        if (actor.role != expectedPayer && !actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Jerarquía de Pago: Este recibo debe ser ejecutado por $expectedPayer.")
            )
        }

        // Apply internal loan balance reductions
        if (receipt.loanCapitalDeduction > 0.0) {
            val loans = allInternalLoans.first().filter {
                it.employeeId == receipt.employeeId && it.status == ApprovalStatus.APPROVED.name && it.remainingBalance > 0.01
            }
            loans.forEach { loan ->
                val reduced = (loan.remainingBalance - (loan.installmentCapital + loan.installmentInterest)).coerceAtLeast(0.0)
                dao.updateInternalLoan(
                    loan.copy(
                        remainingBalance = reduced,
                        status = if (reduced <= 0.01) ApprovalStatus.APPROVED.name else loan.status
                    )
                )
            }
            prefs.adjustBenefitsReserve(receipt.loanCapitalDeduction + receipt.loanInterestDeduction)
        }

        dao.updatePayrollReceipt(receipt.copy(status = PayrollStatus.LIQUIDADO.name))
        recordAudit(
            actor = actor,
            tenantId = receipt.tenantId,
            action = "PAYROLL_LIQUIDATED",
            entityType = "PAYROLL",
            entityId = receipt.id,
            plainDetails = "Pago ejecutado y bloqueado como LIQUIDADO para ${receipt.employeeName} (C$ ${"%.2f".format(receipt.netPayable)}) por ${actor.fullName}."
        )
        return Result.success(Unit)
    }

    // --- 12. Real-Time Connectivity Monitoring Alerts & Audit Reports for Administrators ---
    suspend fun reportActiveSellerInternetLoss(
        seller: UserEntity,
        booth: BoothEntity?,
        serverNowMillis: Long = System.currentTimeMillis()
    ) {
        if (!seller.roleEnum.isStandardSeller || (seller.isOfflineMode && seller.offlineActiveAllowed)) return
        val resolvedBooth = booth ?: dao.observeBoothsByTenant(seller.tenantId).first()
            .firstOrNull { it.assignedSellerId == seller.id }
        val adminId = resolvedBooth?.adminId?.takeIf { it.isNotBlank() }
            ?: seller.administratorId.takeIf { it.isNotBlank() }
            ?: seller.createdByUserId
        val adminUser = if (adminId.isNotBlank()) dao.getUserById(adminId) else null
        val boothDescriptor = if (resolvedBooth != null) {
            "${resolvedBooth.name} (${resolvedBooth.displayBoothCode})"
        } else {
            "Sin puesto asignado"
        }
        val adminDescriptor = adminUser?.fullName ?: "Administrador asignado"
        val alertMessage = "Sin internet: ${seller.fullName} (@${seller.username} • ${seller.roleEnum.labelEs}) está activo en el sistema sin conexión [Puesto: $boothDescriptor]. Ventas y eliminación de boletos bloqueadas."

        dao.insertFraudAlert(
            FraudAnomalyAlertEntity(
                tenantId = seller.tenantId,
                boothId = resolvedBooth?.id.orEmpty(),
                sellerId = seller.id,
                severity = "HIGH",
                category = "NO_INTERNET_ACTIVE_USER",
                message = alertMessage,
                isResolved = false,
                createdAt = serverNowMillis
            )
        )

        recordAudit(
            actor = seller,
            tenantId = seller.tenantId,
            action = "SELLER_INTERNET_DISCONNECTED",
            entityType = "CONNECTIVITY",
            entityId = resolvedBooth?.id ?: seller.id,
            plainDetails = "Reporte a $adminDescriptor: Usuario activo ${seller.fullName} (@${seller.username}, ${seller.roleEnum.labelEs}) sin conexión a internet en $boothDescriptor. Venta y eliminación de boletos bloqueadas hasta restablecer conexión."
        )
    }

    suspend fun reportActiveSellerInternetRestored(
        seller: UserEntity,
        booth: BoothEntity?,
        transportLabel: String = "Conectado"
    ) {
        if (!seller.roleEnum.isStandardSeller) return
        val resolvedBooth = booth ?: dao.observeBoothsByTenant(seller.tenantId).first()
            .firstOrNull { it.assignedSellerId == seller.id }
        val boothDescriptor = if (resolvedBooth != null) {
            "${resolvedBooth.name} (${resolvedBooth.displayBoothCode})"
        } else {
            "Sin puesto asignado"
        }
        recordAudit(
            actor = seller,
            tenantId = seller.tenantId,
            action = "SELLER_INTERNET_RESTORED",
            entityType = "CONNECTIVITY",
            entityId = resolvedBooth?.id ?: seller.id,
            plainDetails = "Conexión a internet restablecida ($transportLabel) para ${seller.fullName} (@${seller.username}, ${seller.roleEnum.labelEs}) en $boothDescriptor. Venta y eliminación de boletos habilitadas."
        )
    }

    suspend fun recordNoInternetBlockedAction(
        actor: UserEntity,
        booth: BoothEntity?,
        action: String,
        plainDetails: String
    ) {
        val resolvedBooth = booth ?: dao.observeBoothsByTenant(actor.tenantId).first()
            .firstOrNull { it.assignedSellerId == actor.id }
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = action,
            entityType = "CONNECTIVITY",
            entityId = resolvedBooth?.id ?: actor.id,
            plainDetails = plainDetails
        )
    }

    /**
     * Generates a critical audit report and security alert visible to Administrator, Management,
     * and Owner whenever a non-Offline user's device experiences timezone alteration, manual clock
     * changes, or critical drift vs. online server time.
     */
    suspend fun reportClockOrTimezoneTamper(
        actor: UserEntity,
        booth: BoothEntity?,
        event: ClockTamperEvent,
        serverNowMillis: Long?
    ) {
        if (actor.isOfflineMode && actor.offlineActiveAllowed) return
        val resolvedBooth = booth ?: dao.observeBoothsByTenant(actor.tenantId).first()
            .firstOrNull { it.assignedSellerId == actor.id }
        val adminId = resolvedBooth?.adminId?.takeIf { it.isNotBlank() }
            ?: actor.administratorId.takeIf { it.isNotBlank() }
            ?: actor.createdByUserId
        val adminUser = if (adminId.isNotBlank()) dao.getUserById(adminId) else null
        val boothDescriptor = if (resolvedBooth != null) {
            "${resolvedBooth.name} (${resolvedBooth.displayBoothCode})"
        } else {
            "Sin puesto asignado"
        }
        val adminDescriptor = adminUser?.fullName ?: "Administrador asignado"
        val timestampMillis = serverNowMillis ?: event.serverMillis ?: event.detectedAtMillis

        val alertMessage = "ALERTA ${event.type.labelEs}: ${actor.fullName} (@${actor.username} • ${actor.roleEnum.labelEs}) en $boothDescriptor. ${event.summaryEs} Reportado a Administrador ($adminDescriptor), Gerencia y Dueño."

        dao.insertFraudAlert(
            FraudAnomalyAlertEntity(
                tenantId = actor.tenantId,
                boothId = resolvedBooth?.id.orEmpty(),
                sellerId = actor.id,
                severity = "CRITICAL",
                category = "CLOCK_TIMEZONE_TAMPER",
                message = alertMessage,
                isResolved = false,
                createdAt = timestampMillis
            )
        )

        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = event.type.auditAction,
            entityType = "CLOCK_SECURITY",
            entityId = resolvedBooth?.id ?: actor.id,
            plainDetails = "Reporte Auditoría [Administrador: $adminDescriptor | Gerencia | Dueño]: ${event.type.labelEs} detectada en usuario ${actor.fullName} (@${actor.username}, ${actor.roleEnum.labelEs}) [$boothDescriptor]. ${event.summaryEs} Validación de ventas/eliminaciones restringida exclusivamente a hora del servidor en línea."
        )
    }
}

