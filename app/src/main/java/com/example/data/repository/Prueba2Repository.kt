package com.example.data.repository

import com.example.data.local.*
import com.example.security.CryptoVault
import com.example.security.SecurityConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
    val printQrEnabled: Boolean = true,
    val printRaffleNameEnabled: Boolean = true,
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
    val allRotatorBoothAssignments: Flow<List<RotatorBoothAssignmentEntity>> = dao.observeAllRotatorBoothAssignments()
    val allSellerNonWorkedShifts: Flow<List<SellerNonWorkedShiftEntity>> = dao.observeAllSellerNonWorkedShifts()
    val allBoothPaperRollConfigs: Flow<List<BoothPaperRollConfigEntity>> = dao.observeAllBoothPaperRollConfigs()
    val allPaperRollConsumptionLogs: Flow<List<PaperRollConsumptionLogEntity>> = dao.observeAllPaperRollConsumptionLogs()
    val allAdminPaperRollAssignments: Flow<List<AdminPaperRollAssignmentEntity>> = dao.observeAllAdminPaperRollAssignments()
    val allAdminPaperRollDistributions: Flow<List<AdminPaperRollDistributionLogEntity>> = dao.observeAllAdminPaperRollDistributions()
    val allAdminUtileriaExpenses: Flow<List<AdminUtileriaExpenseEntity>> = dao.observeAllAdminUtileriaExpenses()
    val allAdminBoothMessages: Flow<List<AdminBoothMessageEntity>> = dao.observeAllAdminBoothMessages()
    val allHrHolidays: Flow<List<HrHolidayEntity>> = dao.observeAllHrHolidays()
    val allHrBenefitOverrides: Flow<List<HrBenefitOverrideEntity>> = dao.observeAllHrBenefitOverrides()
    val allHrContractLiquidations: Flow<List<HrContractLiquidationEntity>> = dao.observeAllHrContractLiquidations()
    val allHrUserChangeHistory: Flow<List<HrUserChangeHistoryEntity>> = dao.observeAllHrUserChangeHistory()
    val allHrPayrollRuns: Flow<List<HrPayrollRunEntity>> = dao.observeAllHrPayrollRuns()
    val allHrBenefitSettlements: Flow<List<HrBenefitSettlementEntity>> = dao.observeAllHrBenefitSettlements()
    val allHrStaffAbsences: Flow<List<HrStaffAbsenceEntity>> = dao.observeAllHrStaffAbsences()
    val allHrLoanFundMovements: Flow<List<HrLoanFundMovementEntity>> = dao.observeAllHrLoanFundMovements()
    val allCajaLoanFundRequests: Flow<List<CajaLoanFundRequestEntity>> = dao.observeAllCajaLoanFundRequests()
    val allAdminPayrollVerifications: Flow<List<AdminPayrollVerificationEntity>> = dao.observeAllAdminPayrollVerifications()
    val allCajaAdminInvoices: Flow<List<CajaAdminInvoiceEntity>> = dao.observeAllCajaAdminInvoices()
    val allCajaInitialFundingInvoices: Flow<List<CajaInitialFundingInvoiceEntity>> = dao.observeAllCajaInitialFundingInvoices()
    val systemPreferences: Flow<SystemPreferences> = prefs.preferencesFlow

    suspend fun saveUserMenuLayout(userId: String, layout: UserMenuLayoutPreferences) {
        prefs.saveUserMenuLayout(userId, layout)
    }

    suspend fun resetUserMenuLayout(userId: String) {
        prefs.resetUserMenuLayout(userId)
    }

    suspend fun markAdminDrawNotificationRead(notificationId: String) {
        dao.markAdminDrawNotificationRead(notificationId)
    }

    suspend fun markAllAdminDrawNotificationsRead(adminId: String) {
        dao.markAllAdminDrawNotificationsRead(adminId)
    }

    suspend fun sendAdminBoothMessage(
        actor: UserEntity,
        title: String,
        body: String,
        category: AdminMessageCategory,
        targetAllBooths: Boolean,
        selectedBoothIds: Set<String>,
        isPriority: Boolean = true,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<AdminBoothMessageEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR) {
            return Result.failure(IllegalStateException("Solo un Administrador puede enviar mensajes a sus puestos."))
        }
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingresa un asunto o título para el mensaje."))
        }
        if (cleanBody.isBlank()) {
            return Result.failure(IllegalArgumentException("Escribe el contenido del mensaje u orientación."))
        }
        val adminBooths = AdminBoothMessagingEngine.resolveAdminOwnedBooths(
            admin = actor,
            allBooths = dao.observeAllBooths().first()
        )
        val validatedBooths = if (targetAllBooths) {
            adminBooths
        } else {
            adminBooths.filter { it.id in selectedBoothIds }
        }
        if (!targetAllBooths && validatedBooths.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecciona al menos un puesto destino."))
        }
        val summary = if (targetAllBooths) {
            if (adminBooths.isNotEmpty()) "Todos los puestos (${adminBooths.size})" else "Todos mis puestos"
        } else {
            validatedBooths.joinToString(", ") { it.name }
        }
        val entity = AdminBoothMessageEntity(
            tenantId = actor.tenantId,
            adminId = actor.id,
            adminName = actor.fullName,
            targetAllBooths = targetAllBooths,
            targetBoothIdsCsv = if (targetAllBooths) "" else validatedBooths.joinToString(",") { it.id },
            targetBoothNamesSummary = summary,
            title = cleanTitle,
            body = cleanBody,
            category = category.name,
            isPriority = isPriority,
            createdAt = serverNowMillis
        )
        dao.upsertAdminBoothMessage(entity)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "ADMIN_BOOTH_MESSAGE_SENT",
            entityType = "ADMIN_MESSAGE",
            entityId = entity.id,
            plainDetails = "Mensaje '${entity.title}' (${category.labelEs}) enviado a $summary"
        )
        return Result.success(entity)
    }

    suspend fun acknowledgeAdminBoothMessage(
        messageId: String,
        user: UserEntity,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<AdminBoothMessageEntity> {
        val current = dao.getAdminBoothMessageById(messageId)
            ?: return Result.failure(IllegalArgumentException("Mensaje no encontrado."))
        val updated = AdminBoothMessagingEngine.appendAcknowledgment(
            message = current,
            user = user,
            acknowledgedAt = serverNowMillis
        )
        if (updated != current) {
            dao.upsertAdminBoothMessage(updated)
        }
        return Result.success(updated)
    }

    suspend fun acknowledgeAllAdminBoothMessagesForUser(
        user: UserEntity,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val allMsgs = dao.observeAllAdminBoothMessages().first()
        val tenantBooths = dao.observeBoothsByTenant(user.tenantId).first()
        val assignments = dao.getRotatorBoothAssignmentsByTenant(user.tenantId)
        val unread = AdminBoothMessagingEngine.messagesForSeller(
            seller = user,
            allMessages = allMsgs,
            tenantBooths = tenantBooths,
            rotatorAssignments = assignments,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        ).filter { !it.isAcknowledgedBy(user.id) }
        unread.forEach { msg ->
            val updated = AdminBoothMessagingEngine.appendAcknowledgment(msg, user, serverNowMillis)
            dao.upsertAdminBoothMessage(updated)
        }
        return unread.size
    }

    suspend fun deleteAdminBoothMessage(
        actor: UserEntity,
        messageId: String
    ): Result<Unit> {
        val existing = dao.getAdminBoothMessageById(messageId)
            ?: return Result.failure(IllegalArgumentException("Mensaje no encontrado."))
        if (actor.roleEnum != UserRole.ADMINISTRATOR || existing.adminId != actor.id) {
            return Result.failure(IllegalStateException("Solo el Administrador que envió el mensaje puede eliminarlo."))
        }
        dao.deleteAdminBoothMessageById(messageId)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "ADMIN_BOOTH_MESSAGE_DELETED",
            entityType = "ADMIN_MESSAGE",
            entityId = existing.id,
            plainDetails = "Mensaje '${existing.title}' eliminado por ${actor.fullName}."
        )
        return Result.success(Unit)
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
        val hash = withContext(Dispatchers.Default) {
            SecurityConstants.hashPassword(password, salt)
        }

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

        // Initialize default draws and official Raffle Names catalog (no default users seeded)
        ensureDefaultDatabaseSeeded(owner)

        recordAudit(
            actor = owner,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            action = "OWNER_BOOTSTRAP_COMPLETE",
            entityType = "USER",
            entityId = owner.id,
            plainDetails = "Cuenta maestra de Dueño inicializada (Cédula: ${owner.idNumber}) con PBKDF2+Salt y 2FA obligatorio. Catálogo oficial de rifas creado sin usuarios predeterminados. Asistente inicial bloqueado."
        )
        return Result.success(owner)
    }

    /**
     * Idempotently initializes the database with:
     * 1. Internal corporate tenant, default daily draws, and official Raffle Names catalog.
     * No default users are seeded; the database starts with 0 users until the Owner is created via setup wizard.
     */
    suspend fun ensureDefaultDatabaseSeeded(owner: UserEntity? = null) = withContext(Dispatchers.IO) {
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
        existingTenants
            .filter { it.tenantId != SecurityConstants.TENANT_INTERNAL }
            .forEach { seedDefaultDrawsForTenant(it.tenantId) }
        seedDefaultRaffleNames(owner)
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
        val existingDraws = dao.observeDrawsByTenant(tenantId).first()
        if (existingDraws.isNotEmpty()) {
            existingDraws.forEach { draw ->
                val updated = when (draw.name.trim()) {
                    "Sorteo Mañana" -> draw.copy(name = "Mañana 11AM", cutoffTime = "11:00")
                    "Sorteo Tarde" -> draw.copy(name = "Tarde 03PM", cutoffTime = "13:00")
                    "Sorteo Noche" -> draw.copy(name = "Noche 09 PM", cutoffTime = "21:00")
                    else -> null
                }
                if (updated != null && (updated.name != draw.name || updated.cutoffTime != draw.cutoffTime)) {
                    dao.updateDraw(updated)
                }
            }
            return
        }
        val defaults = listOf(
            DrawEntity(
                tenantId = tenantId,
                name = "Mañana 11AM",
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
                name = "Tarde 03PM",
                colorHex = 0xFFC9962B,
                cutoffTime = "13:00",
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
                name = "Noche 09 PM",
                colorHex = 0xFF6B3FA0,
                cutoffTime = "21:00",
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

        // System-level Seller & Rotator booth access validation
        val sysPrefs = prefs.preferencesFlow.first()
        if (resolvedUser.roleEnum == UserRole.SELLER) {
            val assignedBooths = dao.observeBoothsByTenant(resolvedUser.tenantId).first()
                .filter { it.assignedSellerId == resolvedUser.id }
            if (assignedBooths.isEmpty()) {
                return Result.failure(
                    IllegalStateException(
                        "Acceso denegado: No tienes un puesto asignado para vender en el sistema. Por favor, contacta con tu Administrador para que te asigne un puesto."
                    )
                )
            }
            val nonSuspendedBooth = assignedBooths.firstOrNull { !it.isSuspended }
                ?: return Result.failure(
                    IllegalStateException(
                        "Acceso denegado: Tu puesto asignado '${assignedBooths.first().name}' se encuentra suspendido. Contacta con tu Administrador."
                    )
                )
            val tenantDraws = dao.observeDrawsByTenant(resolvedUser.tenantId).first()
            val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(resolvedUser.tenantId)
            val activeRotatorLock = RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
                seller = resolvedUser,
                booth = nonSuspendedBooth,
                assignments = tenantAssignments,
                draws = tenantDraws,
                serverNowMillis = System.currentTimeMillis()
            )
            if (activeRotatorLock != null) {
                // Keep booth session clear so the assigned Rotator is NOT blocked during their shift,
                // while Seller POS & ticket deletion remain strictly locked until the assignment finishes.
                prefs.clearActiveSellerBoothSessionForSeller(resolvedUser.id)
                recordAudit(
                    actor = resolvedUser,
                    tenantId = resolvedUser.tenantId,
                    action = "SELLER_LOCKED_BY_ACTIVE_ROTATOR",
                    entityType = "BOOTH",
                    entityId = nonSuspendedBooth.id,
                    plainDetails = activeRotatorLock.message
                )
            } else {
                prefs.setActiveSellerBoothSession(nonSuspendedBooth.id, resolvedUser.id)
            }
        } else if (resolvedUser.roleEnum == UserRole.ROTATOR) {
            val tenantBooths = dao.observeBoothsByTenant(resolvedUser.tenantId).first()
            val tenantDrawsById = dao.observeDrawsByTenant(resolvedUser.tenantId).first().associateBy { it.id }
            val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(resolvedUser.tenantId)
            val nowMs = System.currentTimeMillis()
            val liveBooths = RotatorAssignmentEngine.resolveLiveBoothsForRotator(
                rotatorId = resolvedUser.id,
                tenantBooths = tenantBooths,
                assignments = tenantAssignments,
                drawsById = tenantDrawsById,
                serverNowMillis = nowMs
            )
            if (liveBooths.isNotEmpty() && liveBooths.all {
                    RotatorAssignmentEngine.isBoothBlockedByActiveSeller(it, sysPrefs.activeSellerBoothSessions)
                }
            ) {
                val blockedNames = liveBooths.joinToString(", ") { it.name }
                recordAudit(
                    actor = resolvedUser,
                    tenantId = resolvedUser.tenantId,
                    action = "ROTATOR_LOGIN_GESTION_ONLY",
                    entityType = "SESSION",
                    entityId = resolvedUser.id,
                    plainDetails = "Rotador ingresó a Gestión con modo Venta bloqueado porque el vendedor titular del puesto '$blockedNames' está activo."
                )
            }
        }

        recordAudit(
            actor = resolvedUser,
            tenantId = resolvedUser.tenantId,
            action = if (resolvedUser.roleEnum == UserRole.ROTATOR) "ROTATOR_SESSION_ACTIVE" else method,
            entityType = "SESSION",
            entityId = resolvedUser.id,
            plainDetails = "Inicio de sesión exitoso (${resolvedUser.roleEnum.labelEs})${if (resolvedUser.isOfflineMode) " [Modo Offline]" else ""}"
        )
        return Result.success(resolvedUser)
    }

    private data class CreateUserSpec(
        val actor: UserEntity,
        val username: String,
        val fullName: String,
        val idNumber: String,
        val whatsappContact: String = "",
        val password: String,
        val role: UserRole,
        val isExternalRental: Boolean,
        val externalTenantName: String,
        val maxBoothQuota: Int,
        val maxRotatorsQuota: Int,
        val operationalExpensePct: Double,
        val isOfflineMode: Boolean,
        val compensationType: CompensationType,
        val fixedSalaryPeriod: FixedSalaryPeriod = FixedSalaryPeriod.STANDARD,
        val commissionPct: Double,
        val monthlyFixedSalary: Double,
        val biweeklyFixedSalary: Double = 0.0,
        val dailyWage: Double,
        val shift1Wage: Double,
        val shift2Wage: Double,
        val shift3Wage: Double,
        val goalBonusAmount: Double,
        val facialBiometricEnabled: Boolean,
        val assignedAdministratorId: String,
        val assignedRaffleId: String
    )

    private data class ResolvedCreateUserCompensation(
        val fixedSalaryPeriod: FixedSalaryPeriod,
        val commissionPct: Double,
        val monthlyFixedSalary: Double,
        val biweeklyFixedSalary: Double,
        val shift1Wage: Double,
        val shift2Wage: Double,
        val shift3Wage: Double,
        val dailyWage: Double,
        val goalBonusAmount: Double
    )

    private data class ResolvedUserHierarchy(
        val resolvedAdminId: String,
        val resolvedRaffleId: String,
        val resolvedRaffleName: String,
        val targetTenantId: String,
        val inheritedExternal: Boolean,
        val inheritedCompanyName: String
    )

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
        maxRotatorsQuota: Int = 1,
        operationalExpensePct: Double = 3.0,
        isOfflineMode: Boolean = false,
        compensationType: CompensationType = CompensationType.PERCENTAGE,
        commissionPct: Double = 10.0,
        monthlyFixedSalary: Double = 0.0,
        dailyWage: Double = 0.0,
        shift1Wage: Double = 0.0,
        shift2Wage: Double = 0.0,
        shift3Wage: Double = 0.0,
        goalBonusAmount: Double = 0.0,
        facialBiometricEnabled: Boolean = false,
        assignedAdministratorId: String = "",
        assignedRaffleId: String = "",
        whatsappContact: String = "",
        fixedSalaryPeriod: FixedSalaryPeriod = FixedSalaryPeriod.STANDARD,
        biweeklyFixedSalary: Double = 0.0
    ): Result<UserEntity> {
        val spec = CreateUserSpec(
            actor = actor,
            username = username,
            fullName = fullName,
            idNumber = idNumber,
            whatsappContact = whatsappContact,
            password = password,
            role = role,
            isExternalRental = isExternalRental,
            externalTenantName = externalTenantName,
            maxBoothQuota = maxBoothQuota,
            maxRotatorsQuota = maxRotatorsQuota,
            operationalExpensePct = operationalExpensePct,
            isOfflineMode = isOfflineMode,
            compensationType = compensationType,
            fixedSalaryPeriod = fixedSalaryPeriod,
            commissionPct = commissionPct,
            monthlyFixedSalary = monthlyFixedSalary,
            biweeklyFixedSalary = biweeklyFixedSalary,
            dailyWage = dailyWage,
            shift1Wage = shift1Wage,
            shift2Wage = shift2Wage,
            shift3Wage = shift3Wage,
            goalBonusAmount = goalBonusAmount,
            facialBiometricEnabled = facialBiometricEnabled,
            assignedAdministratorId = assignedAdministratorId,
            assignedRaffleId = assignedRaffleId
        )
        return createUserInternal(spec)
    }

    private fun normalizeIdNumber(raw: String): String =
        raw.filter { it.isLetterOrDigit() }.uppercase(java.util.Locale.US)

    private fun validateCreateUserInputs(spec: CreateUserSpec): Result<Unit> {
        val actor = spec.actor
        val role = spec.role
        if (role == UserRole.OWNER) {
            return Result.failure(IllegalStateException("Solo puede existir la cuenta maestra del Dueño."))
        }
        if (role == UserRole.MANAGEMENT) {
            return Result.failure(IllegalStateException("No está permitido crear usuarios de tipo Gerente."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && role !in listOf(UserRole.SELLER, UserRole.ROTATOR)) {
            return Result.failure(IllegalStateException("Un Administrador solo puede crear cuentas de Vendedor o Rotador/Suplente."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && spec.compensationType != CompensationType.PERCENTAGE) {
            return Result.failure(
                IllegalStateException("Normativa: Un Administrador solo puede agregar usuarios por Comisión %. Los usuarios de Salario Fijo únicamente pueden ser creados por Gerencia o Dueño.")
            )
        }
        if (actor.roleEnum.isExecutive && role.isStandardSeller && spec.assignedAdministratorId.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Debe seleccionar un Administrador con cupo disponible para asignar este ${role.labelEs}.")
            )
        }
        if (actor.roleEnum !in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.ADMINISTRATOR)) {
            return Result.failure(IllegalStateException("Su rol no tiene permisos para crear usuarios."))
        }
        if (spec.isOfflineMode && !role.isStandardSeller) {
            return Result.failure(IllegalStateException("Normativa: El modo Offline está restringido exclusivamente a Vendedores y Rotadores/Suplentes."))
        }
        if (spec.fullName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("El nombre completo del usuario es obligatorio."))
        }
        if (spec.idNumber.trim().length < 4) {
            return Result.failure(IllegalArgumentException("El número de cédula/identificación es obligatorio (mín. 4 caracteres)."))
        }
        if (spec.username.trim().length < 3 || spec.password.length < 6) {
            return Result.failure(IllegalArgumentException("Usuario (mín. 3 chars) y contraseña (mín. 6 chars) son obligatorios."))
        }
        return Result.success(Unit)
    }

    private fun resolveCreateUserCompensation(spec: CreateUserSpec): Result<ResolvedCreateUserCompensation> {
        return when (spec.compensationType) {
            CompensationType.PERCENTAGE -> {
                if (spec.commissionPct <= 0.0 || spec.commissionPct > 50.0) {
                    Result.failure(IllegalArgumentException("Tipo Comisión % seleccionado: ingrese un porcentaje válido mayor a 0% y hasta 50%."))
                } else {
                    Result.success(
                        ResolvedCreateUserCompensation(
                            fixedSalaryPeriod = FixedSalaryPeriod.STANDARD,
                            commissionPct = spec.commissionPct,
                            monthlyFixedSalary = 0.0,
                            biweeklyFixedSalary = 0.0,
                            shift1Wage = 0.0,
                            shift2Wage = 0.0,
                            shift3Wage = 0.0,
                            dailyWage = 0.0,
                            goalBonusAmount = 0.0
                        )
                    )
                }
            }
            CompensationType.FIXED -> {
                if (spec.fixedSalaryPeriod == FixedSalaryPeriod.BIWEEKLY) {
                    val resolvedBiweekly = spec.biweeklyFixedSalary.coerceAtLeast(0.0)
                    if (resolvedBiweekly <= 0.0) {
                        Result.failure(IllegalArgumentException("Tipo Salario Fijo Quincenal seleccionado: ingrese un monto quincenal mayor a C$ 0."))
                    } else {
                        val dailyEquiv = kotlin.math.round((resolvedBiweekly / 15.0) * 100.0) / 100.0
                        val cS1: Double
                        val cS2: Double
                        val cS3: Double
                        if (spec.role.isStandardSeller) {
                            val rawS1 = spec.shift1Wage.coerceAtLeast(0.0)
                            val rawS2 = spec.shift2Wage.coerceAtLeast(0.0)
                            val rawS3 = spec.shift3Wage.coerceAtLeast(0.0)
                            if (rawS1 + rawS2 + rawS3 > 0.0) {
                                cS1 = rawS1
                                cS2 = rawS2
                                cS3 = rawS3
                            } else {
                                cS1 = kotlin.math.round((dailyEquiv * 0.30) * 100.0) / 100.0
                                cS2 = kotlin.math.round((dailyEquiv * 0.30) * 100.0) / 100.0
                                cS3 = kotlin.math.round(((dailyEquiv - cS1 - cS2).coerceAtLeast(0.0)) * 100.0) / 100.0
                            }
                        } else {
                            cS1 = 0.0
                            cS2 = 0.0
                            cS3 = 0.0
                        }
                        Result.success(
                            ResolvedCreateUserCompensation(
                                fixedSalaryPeriod = FixedSalaryPeriod.BIWEEKLY,
                                commissionPct = 0.0,
                                monthlyFixedSalary = 0.0,
                                biweeklyFixedSalary = resolvedBiweekly,
                                shift1Wage = cS1,
                                shift2Wage = cS2,
                                shift3Wage = cS3,
                                dailyWage = dailyEquiv,
                                goalBonusAmount = spec.goalBonusAmount.coerceAtLeast(0.0)
                            )
                        )
                    }
                } else if (spec.role.isStandardSeller) {
                    val cS1 = spec.shift1Wage.coerceAtLeast(0.0)
                    val cS2 = spec.shift2Wage.coerceAtLeast(0.0)
                    val cS3 = spec.shift3Wage.coerceAtLeast(0.0)
                    val sumShifts = cS1 + cS2 + cS3
                    val resolvedDaily = if (sumShifts > 0.0) sumShifts else spec.dailyWage.coerceAtLeast(0.0)
                    if (resolvedDaily <= 0.0) {
                        Result.failure(IllegalArgumentException("Tipo Salario Fijo seleccionado: ingrese un monto de salario diario/por sorteo mayor a C$ 0."))
                    } else {
                        Result.success(
                            ResolvedCreateUserCompensation(
                                fixedSalaryPeriod = FixedSalaryPeriod.STANDARD,
                                commissionPct = 0.0,
                                monthlyFixedSalary = 0.0,
                                biweeklyFixedSalary = 0.0,
                                shift1Wage = cS1,
                                shift2Wage = cS2,
                                shift3Wage = cS3,
                                dailyWage = resolvedDaily,
                                goalBonusAmount = spec.goalBonusAmount.coerceAtLeast(0.0)
                            )
                        )
                    }
                } else {
                    val resolvedMonthly = spec.monthlyFixedSalary.coerceAtLeast(0.0)
                    if (resolvedMonthly <= 0.0) {
                        Result.failure(IllegalArgumentException("Tipo Salario Fijo para ${spec.role.labelEs}: ingrese un monto de salario mensual mayor a C$ 0."))
                    } else {
                        Result.success(
                            ResolvedCreateUserCompensation(
                                fixedSalaryPeriod = FixedSalaryPeriod.STANDARD,
                                commissionPct = 0.0,
                                monthlyFixedSalary = resolvedMonthly,
                                biweeklyFixedSalary = 0.0,
                                shift1Wage = 0.0,
                                shift2Wage = 0.0,
                                shift3Wage = 0.0,
                                dailyWage = resolvedMonthly / 30.0,
                                goalBonusAmount = spec.goalBonusAmount.coerceAtLeast(0.0)
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun checkAdminUserCreationQuota(spec: CreateUserSpec): Result<Unit> {
        val actor = spec.actor
        val role = spec.role
        if (!role.isStandardSeller) return Result.success(Unit)

        val targetAdmin: UserEntity = when {
            actor.roleEnum == UserRole.ADMINISTRATOR -> actor
            actor.roleEnum.isExecutive -> {
                val adminId = spec.assignedAdministratorId.trim()
                val found = if (adminId.isNotBlank()) dao.getUserById(adminId) else null
                if (found == null || found.roleEnum != UserRole.ADMINISTRATOR || !found.isActive || found.isLiquidated) {
                    return Result.failure(
                        IllegalArgumentException("Debe seleccionar un Administrador activo para asignar este ${role.labelEs}.")
                    )
                }
                found
            }
            else -> return Result.success(Unit)
        }

        return when (role) {
            UserRole.SELLER -> {
                val activeSellers = dao.countRegularSellersCreatedByAdmin(targetAdmin.id)
                val occupiedBooths = dao.countOccupiedBoothsByAdmin(targetAdmin.id)
                val effectiveUsedSlots = maxOf(activeSellers, occupiedBooths)
                if (targetAdmin.maxBoothQuota <= 0 || effectiveUsedSlots >= targetAdmin.maxBoothQuota) {
                    val denialMessage = if (actor.roleEnum.isExecutive && spec.compensationType == CompensationType.FIXED) {
                        "Registro denegado: El administrador ${targetAdmin.fullName} no tiene espacio disponible para asignar un vendedor ($effectiveUsedSlots/${targetAdmin.maxBoothQuota} ocupados). No se permite agregar un vendedor de pago fijo para evitar incluirlo en nómina sin asignación activa."
                    } else {
                        "Tope máximo de vendedores alcanzado para ${targetAdmin.fullName} ($effectiveUsedSlots/${targetAdmin.maxBoothQuota}). No se pueden asignar más vendedores hasta ampliar su cuota."
                    }
                    Result.failure(IllegalStateException(denialMessage))
                } else {
                    Result.success(Unit)
                }
            }
            UserRole.ROTATOR -> {
                val createdRotators = dao.countRotatorsCreatedByAdmin(targetAdmin.id)
                if (targetAdmin.maxRotatorsQuota <= 0 || createdRotators >= targetAdmin.maxRotatorsQuota) {
                    Result.failure(
                        IllegalStateException(
                            "Tope máximo de rotadores alcanzado para ${targetAdmin.fullName} ($createdRotators/${targetAdmin.maxRotatorsQuota}). No se pueden asignar más rotadores hasta ampliar su cuota."
                        )
                    )
                } else {
                    Result.success(Unit)
                }
            }
            else -> Result.success(Unit)
        }
    }

    private suspend fun resolveUserHierarchyAndTenant(spec: CreateUserSpec): Result<ResolvedUserHierarchy> {
        val actor = spec.actor
        val role = spec.role

        // Automatic default Administrator ID binding for Sellers & Rotators
        val resolvedAdminId = when {
            actor.roleEnum == UserRole.ADMINISTRATOR && role.isStandardSeller -> actor.id
            role.isStandardSeller -> spec.assignedAdministratorId.trim()
            else -> ""
        }
        val linkedAdmin: UserEntity? = if (resolvedAdminId.isNotBlank()) dao.getUserById(resolvedAdminId) else null

        // Mandatory Raffle Assignment for Administrator Accounts & Inheritance to Downstream Hierarchy
        val resolvedRaffleId: String
        val resolvedRaffleName: String
        when {
            role == UserRole.ADMINISTRATOR -> {
                val raffle = if (spec.assignedRaffleId.isNotBlank()) dao.getRaffleNameById(spec.assignedRaffleId.trim()) else null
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
            role == UserRole.ADMINISTRATOR && spec.isExternalRental && actor.roleEnum.isExecutive -> {
                val newTenantId = "tenant_ext_${UUID.randomUUID().toString().take(8)}"
                val companyTitle = spec.externalTenantName.trim().ifBlank { "Renta SaaS: ${spec.fullName.trim()}" }
                dao.insertTenant(
                    TenantEntity(
                        tenantId = newTenantId,
                        name = companyTitle,
                        isInternal = false,
                        maxBooths = spec.maxBoothQuota.coerceAtLeast(1),
                        isActive = true
                    )
                )
                seedDefaultDrawsForTenant(newTenantId)
                targetTenantId = newTenantId
                inheritedExternal = true
                inheritedCompanyName = companyTitle
            }
            actor.roleEnum == UserRole.ADMINISTRATOR -> {
                targetTenantId = actor.tenantId
                inheritedExternal = actor.isExternalRental
                inheritedCompanyName = actor.externalCompanyName
            }
            linkedAdmin != null -> {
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

        return Result.success(
            ResolvedUserHierarchy(
                resolvedAdminId = resolvedAdminId,
                resolvedRaffleId = resolvedRaffleId,
                resolvedRaffleName = resolvedRaffleName,
                targetTenantId = targetTenantId,
                inheritedExternal = inheritedExternal,
                inheritedCompanyName = inheritedCompanyName
            )
        )
    }

    private suspend fun createUserInternal(spec: CreateUserSpec): Result<UserEntity> {
        val inputValidation = validateCreateUserInputs(spec)
        if (inputValidation.isFailure) {
            return Result.failure(inputValidation.exceptionOrNull() ?: IllegalArgumentException("Datos de usuario inválidos."))
        }
        if (dao.getUserByUsername(spec.username.trim()) != null) {
            return Result.failure(IllegalArgumentException("El nombre de usuario '${spec.username.trim()}' ya existe."))
        }
        val normalizedId = normalizeIdNumber(spec.idNumber)
        if (normalizedId.isNotEmpty()) {
            val existingById = dao.getUserByNormalizedIdNumber(normalizedId)
            if (existingById != null) {
                return Result.failure(
                    IllegalArgumentException(
                        "Ya existe un usuario registrado con el número de cédula '${spec.idNumber.trim()}' (@${existingById.username} - ${existingById.fullName}). No se permiten cédulas duplicadas."
                    )
                )
            }
        }

        val compResult = resolveCreateUserCompensation(spec)
        if (compResult.isFailure) {
            return Result.failure(compResult.exceptionOrNull() ?: IllegalArgumentException("Compensación inválida."))
        }
        val comp = compResult.getOrThrow()

        val quotaResult = checkAdminUserCreationQuota(spec)
        if (quotaResult.isFailure) {
            return Result.failure(quotaResult.exceptionOrNull() ?: IllegalStateException("Cuota máxima alcanzada."))
        }

        val hierarchyResult = resolveUserHierarchyAndTenant(spec)
        if (hierarchyResult.isFailure) {
            return Result.failure(hierarchyResult.exceptionOrNull() ?: IllegalArgumentException("Error resolviendo jerarquía."))
        }
        val hierarchy = hierarchyResult.getOrThrow()

        val salt = SecurityConstants.generateSalt()
        val hash = SecurityConstants.hashPassword(spec.password, salt)
        val effectiveOffline = spec.isOfflineMode && spec.role.isStandardSeller
        val deviceId = if (effectiveOffline) cryptoVault.getBoundDeviceId() else ""

        val sanitizedWhatsapp = spec.whatsappContact.filter { it.isDigit() }.take(15)
        val newUser = UserEntity(
            tenantId = hierarchy.targetTenantId,
            username = spec.username.trim(),
            fullName = spec.fullName.trim(),
            idNumber = spec.idNumber.trim(),
            whatsappContact = sanitizedWhatsapp,
            role = spec.role.name,
            passwordHash = hash,
            passwordSalt = salt,
            twoFactorCode = "0000",
            facialBiometricEnabled = spec.facialBiometricEnabled,
            isActive = true,
            isOfflineMode = effectiveOffline,
            offlineActiveAllowed = true,
            boundDeviceId = deviceId,
            isExternalRental = hierarchy.inheritedExternal,
            externalCompanyName = hierarchy.inheritedCompanyName,
            maxBoothQuota = spec.maxBoothQuota.coerceAtLeast(1),
            maxRotatorsQuota = spec.maxRotatorsQuota.coerceAtLeast(0),
            operationalExpensePct = spec.operationalExpensePct.coerceIn(0.0, 50.0),
            compensationType = spec.compensationType.name,
            fixedSalaryPeriod = comp.fixedSalaryPeriod.name,
            commissionPct = comp.commissionPct,
            monthlyFixedSalary = comp.monthlyFixedSalary,
            biweeklyFixedSalary = comp.biweeklyFixedSalary,
            dailyWage = comp.dailyWage,
            shift1Wage = comp.shift1Wage,
            shift2Wage = comp.shift2Wage,
            shift3Wage = comp.shift3Wage,
            goalBonusAmount = comp.goalBonusAmount,
            administratorId = hierarchy.resolvedAdminId,
            assignedRaffleId = hierarchy.resolvedRaffleId,
            assignedRaffleName = hierarchy.resolvedRaffleName,
            createdByUserId = spec.actor.id
        )
        dao.insertUser(newUser)

        val salaryAuditDetail = when {
            spec.compensationType == CompensationType.PERCENTAGE -> "Com=${comp.commissionPct}%"
            comp.fixedSalaryPeriod == FixedSalaryPeriod.BIWEEKLY -> "SalarioQuincenal=C$ ${comp.biweeklyFixedSalary}"
            spec.role.isStandardSeller -> "FijoDiario=C$ ${comp.dailyWage}"
            else -> "SalarioMensual=C$ ${comp.monthlyFixedSalary}"
        }
        recordAudit(
            actor = spec.actor,
            tenantId = hierarchy.targetTenantId,
            action = "USER_CREATED",
            entityType = "USER",
            entityId = newUser.id,
            plainDetails = "Usuario ${newUser.username} (${spec.role.labelEs}) creado. Cédula=${newUser.idNumber}, WhatsApp=${newUser.whatsappContact.ifBlank { "N/A" }}, Pago=${newUser.compensationDisplayLabel} ($salaryAuditDetail), Rifa=${hierarchy.resolvedRaffleName.ifBlank { "N/A" }}, Clasificación=${if (hierarchy.inheritedExternal) "EXTERNO (${hierarchy.inheritedCompanyName})" else "INTERNO"}, CuotaPuestos=${spec.maxBoothQuota}, CuotaRotadores=${spec.maxRotatorsQuota}, Offline=$effectiveOffline, VinculaciónPorDefecto administrator_id=${hierarchy.resolvedAdminId.ifBlank { "N/A" }}"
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
        monthlyFixedSalary: Double = target.monthlyFixedSalary,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        newPassword: String,
        facialBiometricEnabled: Boolean,
        assignedRaffleId: String = target.assignedRaffleId,
        maxRotatorsQuota: Int = target.maxRotatorsQuota,
        twoFactorCode: String,
        whatsappContact: String = target.whatsappContact,
        fixedSalaryPeriod: FixedSalaryPeriod = target.fixedSalaryPeriodEnum,
        biweeklyFixedSalary: Double = target.biweeklyFixedSalary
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
        val normalizedEditId = normalizeIdNumber(idNumber)
        if (normalizedEditId.isNotEmpty()) {
            val existingById = dao.getUserByNormalizedIdNumber(normalizedEditId, excludeUserId = target.id)
            if (existingById != null) {
                return Result.failure(
                    IllegalArgumentException(
                        "Ya existe otro usuario registrado con el número de cédula '${idNumber.trim()}' (@${existingById.username} - ${existingById.fullName}). No se permiten cédulas duplicadas."
                    )
                )
            }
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
        val effPeriod: FixedSalaryPeriod
        val effCommPct: Double
        val effMonthlySalary: Double
        val effBiweeklySalary: Double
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
                effPeriod = FixedSalaryPeriod.STANDARD
                effCommPct = commissionPct
                effMonthlySalary = 0.0
                effBiweeklySalary = 0.0
                effS1 = 0.0
                effS2 = 0.0
                effS3 = 0.0
                effDaily = 0.0
                effBonus = 0.0
            }
            CompensationType.FIXED -> {
                if (fixedSalaryPeriod == FixedSalaryPeriod.BIWEEKLY) {
                    val resolvedBiweekly = biweeklyFixedSalary.coerceAtLeast(0.0)
                    if (resolvedBiweekly <= 0.0) {
                        return Result.failure(IllegalArgumentException("Tipo Salario Fijo Quincenal activo: ingrese un monto quincenal mayor a C$ 0."))
                    }
                    val dailyEquiv = kotlin.math.round((resolvedBiweekly / 15.0) * 100.0) / 100.0
                    effPeriod = FixedSalaryPeriod.BIWEEKLY
                    effCommPct = 0.0
                    effMonthlySalary = 0.0
                    effBiweeklySalary = resolvedBiweekly
                    if (resolvedRole.isStandardSeller) {
                        val rawS1 = shift1Wage.coerceAtLeast(0.0)
                        val rawS2 = shift2Wage.coerceAtLeast(0.0)
                        val rawS3 = shift3Wage.coerceAtLeast(0.0)
                        if (rawS1 + rawS2 + rawS3 > 0.0) {
                            effS1 = rawS1
                            effS2 = rawS2
                            effS3 = rawS3
                        } else {
                            effS1 = kotlin.math.round((dailyEquiv * 0.30) * 100.0) / 100.0
                            effS2 = kotlin.math.round((dailyEquiv * 0.30) * 100.0) / 100.0
                            effS3 = kotlin.math.round(((dailyEquiv - effS1 - effS2).coerceAtLeast(0.0)) * 100.0) / 100.0
                        }
                    } else {
                        effS1 = 0.0
                        effS2 = 0.0
                        effS3 = 0.0
                    }
                    effDaily = dailyEquiv
                    effBonus = goalBonusAmount.coerceAtLeast(0.0)
                } else if (resolvedRole.isStandardSeller) {
                    val cS1 = shift1Wage.coerceAtLeast(0.0)
                    val cS2 = shift2Wage.coerceAtLeast(0.0)
                    val cS3 = shift3Wage.coerceAtLeast(0.0)
                    val sumShifts = cS1 + cS2 + cS3
                    if (sumShifts <= 0.0) {
                        return Result.failure(IllegalArgumentException("Tipo Salario Fijo seleccionado: ingrese al menos un sorteo con monto mayor a C$ 0."))
                    }
                    effPeriod = FixedSalaryPeriod.STANDARD
                    effCommPct = 0.0
                    effMonthlySalary = 0.0
                    effBiweeklySalary = 0.0
                    effS1 = cS1
                    effS2 = cS2
                    effS3 = cS3
                    effDaily = sumShifts
                    effBonus = goalBonusAmount.coerceAtLeast(0.0)
                } else {
                    val resolvedMonthly = monthlyFixedSalary.coerceAtLeast(0.0)
                    if (resolvedMonthly <= 0.0) {
                        return Result.failure(IllegalArgumentException("Tipo Salario Fijo para ${resolvedRole.labelEs}: ingrese un salario mensual mayor a C$ 0."))
                    }
                    effPeriod = FixedSalaryPeriod.STANDARD
                    effCommPct = 0.0
                    effMonthlySalary = resolvedMonthly
                    effBiweeklySalary = 0.0
                    effS1 = 0.0
                    effS2 = 0.0
                    effS3 = 0.0
                    effDaily = resolvedMonthly / 30.0
                    effBonus = goalBonusAmount.coerceAtLeast(0.0)
                }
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

        val sanitizedWhatsapp = whatsappContact.filter { it.isDigit() }.take(15)
        val updated = target.copy(
            fullName = fullName.trim(),
            idNumber = idNumber.trim(),
            whatsappContact = sanitizedWhatsapp,
            role = resolvedRole.name,
            compensationType = compensationType.name,
            fixedSalaryPeriod = effPeriod.name,
            commissionPct = effCommPct,
            monthlyFixedSalary = effMonthlySalary,
            biweeklyFixedSalary = effBiweeklySalary,
            dailyWage = effDaily,
            shift1Wage = effS1,
            shift2Wage = effS2,
            shift3Wage = effS3,
            goalBonusAmount = effBonus,
            maxRotatorsQuota = if (resolvedRole == UserRole.ADMINISTRATOR) maxRotatorsQuota.coerceAtLeast(0) else target.maxRotatorsQuota,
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
            plainDetails = "Dueño modificó usuario @${target.username} (2FA verificado): Nombre '${target.fullName}'->'${updated.fullName}', Cédula '${target.idNumber}'->'${updated.idNumber}', WhatsApp '${target.whatsappContact.ifBlank { "N/A" }}'->'${updated.whatsappContact.ifBlank { "N/A" }}', Rol ${target.role}->${updated.role}, Pago=${updated.compensationDisplayLabel} (Com=${effCommPct}%, Mensual=C$ $effMonthlySalary, Quincenal=C$ $effBiweeklySalary, Diario=C$ $effDaily), Rotadores=${updated.maxRotatorsQuota}, Rifa=${nextRaffleName.ifBlank { "N/A" }}, PasswordActualizada=${newPassword.isNotBlank()}"
        )
        return Result.success(updated)
    }

    /**
     * Allows an authenticated Seller or Rotator to change their own password while strictly
     * preserving their username and account ownership. Re-verifies current password before
     * re-hashing with a fresh random PBKDF2 salt so unauthorized terminals cannot reuse credentials.
     */
    suspend fun changeOwnSellerPassword(
        actor: UserEntity,
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<UserEntity> {
        if (!actor.roleEnum.isStandardSeller) {
            return Result.failure(IllegalStateException("Esta opción está disponible exclusivamente para cuentas de Vendedor y Rotador/Suplente."))
        }
        val freshUser = dao.getUserById(actor.id)
            ?: return Result.failure(IllegalStateException("No se encontró la cuenta activa del usuario."))
        if (!freshUser.isActive) {
            return Result.failure(IllegalStateException("La cuenta se encuentra suspendida y no puede actualizar su contraseña."))
        }
        if (currentPassword.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingrese su contraseña actual para verificar su identidad."))
        }
        if (!SecurityConstants.verifyPassword(currentPassword, freshUser.passwordSalt, freshUser.passwordHash)) {
            return Result.failure(IllegalArgumentException("La contraseña actual ingresada es incorrecta."))
        }
        if (newPassword.length < 6) {
            return Result.failure(IllegalArgumentException("La nueva contraseña debe tener al menos 6 caracteres."))
        }
        if (newPassword != confirmPassword) {
            return Result.failure(IllegalArgumentException("La confirmación no coincide con la nueva contraseña."))
        }
        if (newPassword == currentPassword) {
            return Result.failure(IllegalArgumentException("La nueva contraseña debe ser diferente a la contraseña actual."))
        }

        val newSalt = SecurityConstants.generateSalt()
        val newHash = SecurityConstants.hashPassword(newPassword, newSalt)
        val updated = freshUser.copy(
            passwordSalt = newSalt,
            passwordHash = newHash
        )
        dao.updateUser(updated)
        recordAudit(
            actor = updated,
            tenantId = updated.tenantId,
            action = "SELLER_SELF_PASSWORD_CHANGED",
            entityType = "USER",
            entityId = updated.id,
            plainDetails = "Usuario @${updated.username} (${updated.roleEnum.labelEs}) actualizó su propia contraseña manteniendo el mismo nombre de usuario (Hash PBKDF2+Salt renovado)."
        )
        return Result.success(updated)
    }

    /**
     * Self-service password change for ALL departments EXCEPT Seller
     * (Owner, Management, Administrator, Cashier, HR, Rotator).
     * Strictly prohibits changing the username (`freshUser.username` is preserved verbatim).
     */
    suspend fun changeOwnAccountPassword(
        actor: UserEntity,
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<UserEntity> {
        if (actor.roleEnum == UserRole.SELLER) {
            return Result.failure(IllegalStateException("Este módulo aplica para todos los departamentos excepto Vendedor."))
        }
        val freshUser = dao.getUserById(actor.id)
            ?: return Result.failure(IllegalStateException("No se encontró la cuenta activa del usuario."))
        if (!freshUser.isActive) {
            return Result.failure(IllegalStateException("La cuenta se encuentra suspendida y no puede actualizar su contraseña."))
        }
        if (currentPassword.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingrese su contraseña actual para verificar su identidad."))
        }
        if (!SecurityConstants.verifyPassword(currentPassword, freshUser.passwordSalt, freshUser.passwordHash)) {
            return Result.failure(IllegalArgumentException("La contraseña actual ingresada es incorrecta."))
        }
        if (newPassword.length < 6) {
            return Result.failure(IllegalArgumentException("La nueva contraseña debe tener al menos 6 caracteres."))
        }
        if (newPassword != confirmPassword) {
            return Result.failure(IllegalArgumentException("La confirmación no coincide con la nueva contraseña."))
        }
        if (newPassword == currentPassword) {
            return Result.failure(IllegalArgumentException("La nueva contraseña debe ser diferente a la contraseña actual."))
        }

        val newSalt = SecurityConstants.generateSalt()
        val newHash = SecurityConstants.hashPassword(newPassword, newSalt)
        val updated = freshUser.copy(
            passwordSalt = newSalt,
            passwordHash = newHash
        )
        dao.updateUser(updated)
        recordAudit(
            actor = updated,
            tenantId = updated.tenantId,
            action = "DEPARTMENT_SELF_PASSWORD_CHANGED",
            entityType = "USER",
            entityId = updated.id,
            plainDetails = "Usuario @${updated.username} (${updated.roleEnum.labelEs}) actualizó su contraseña manteniendo el usuario bloqueado/inalterado."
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
        newRotatorsQuota: Int = admin.maxRotatorsQuota,
        newExpensePct: Double
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo Gerencia o Dueño pueden ajustar cuotas de Administradores."))
        }
        val clampedBoothQuota = newQuota.coerceAtLeast(1)
        val clampedRotatorsQuota = newRotatorsQuota.coerceAtLeast(0)
        val clampedExpense = newExpensePct.coerceIn(0.0, 50.0)
        dao.updateUser(
            admin.copy(
                maxBoothQuota = clampedBoothQuota,
                maxRotatorsQuota = clampedRotatorsQuota,
                operationalExpensePct = clampedExpense
            )
        )
        recordAudit(
            actor = actor,
            tenantId = admin.tenantId,
            action = "ADMIN_QUOTA_UPDATED",
            entityType = "USER",
            entityId = admin.id,
            plainDetails = "Admin ${admin.username}: cuota puestos ${admin.maxBoothQuota} -> $clampedBoothQuota, cuota rotadores ${admin.maxRotatorsQuota} -> $clampedRotatorsQuota, % deducible ${admin.operationalExpensePct}% -> $clampedExpense%"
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
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException(
                    "Prohibido: RRHH y otros roles no pueden eliminar usuarios. Solo Gerencia y Dueño pueden eliminar permanentemente; para dar de baja use el menú Liquidación."
                )
            )
        }
        if (target.roleEnum == UserRole.OWNER) {
            return Result.failure(IllegalStateException("No se puede eliminar la cuenta maestra del Dueño."))
        }
        if (target.roleEnum == UserRole.MANAGEMENT && actor.roleEnum != UserRole.OWNER) {
            return Result.failure(IllegalStateException("Solo el Dueño puede eliminar una cuenta de Gerencia."))
        }
        if (twoFactorCode.trim() != actor.twoFactorCode) {
            return Result.failure(IllegalArgumentException("Código 2FA de ${actor.roleEnum.labelEs} inválido."))
        }
        dao.deleteUserById(target.id)
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = target.tenantId,
                targetUserId = target.id,
                targetUsername = target.username,
                targetFullName = target.fullName,
                targetRole = target.role,
                changeType = HrChangeType.DELETED.name,
                changesSummary = "Usuario eliminado permanentemente (${target.roleEnum.labelEs}, ${target.compensationDisplayLabel}, Puesto: ${target.assignedBoothName.ifBlank { "Sin puesto" }}) con validación 2FA.",
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs
            )
        )
        recordAudit(
            actor = actor,
            tenantId = target.tenantId,
            action = "USER_DELETED_PERMANENT",
            entityType = "USER",
            entityId = target.id,
            plainDetails = "Usuario ${target.username} (${target.role}) eliminado definitivamente por ${actor.roleEnum.labelEs} (${actor.fullName}) con 2FA."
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
        val normalizedNumber = number.padStart(2, '0')
        val origin = if (isRestricted) NumberRuleEntity.SOURCE_OWNER else NumberRuleEntity.SOURCE_NONE
        dao.upsertNumberRule(
            NumberRuleEntity(
                drawId = draw.id,
                tenantId = draw.tenantId,
                number = normalizedNumber,
                isRestricted = isRestricted,
                customCap = cleanCap,
                restrictionSource = origin
            )
        )
        recordAudit(
            actor = actor,
            tenantId = draw.tenantId,
            action = "NUMBER_RULE_UPDATED",
            entityType = "NUMBER_RULE",
            entityId = "${draw.id}_$normalizedNumber",
            plainDetails = "Sorteo ${draw.name} Nº $normalizedNumber -> Restringido=$isRestricted (Origen: ${if (isRestricted) "Dueño" else "Normal"}), Tope Opcional=${cleanCap?.let { "C$ ${"%.2f".format(it)}" } ?: "Solo Riesgo Global"}"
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
        actor: UserEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val draws = dao.observeDrawsByTenant(tenantId).first()
        var upsertedCount = 0
        var newlyGeneratedTodayDraws = false
        if (draws.isNotEmpty()) {
            val existingEntries = dao.getDailyDrawRegistryByTenant(tenantId)
            val isInternal = tenantId == SecurityConstants.TENANT_INTERNAL
            val finishedRecords = if (isInternal) dao.getFinishedDrawRecordsByTenant(tenantId) else emptyList()
            val tenantTickets = if (isInternal) dao.observeTicketsByTenant(tenantId).first() else emptyList()

            val toUpsert = DailyDrawRegistryBuilder.buildEntriesToUpsert(
                tenantId = tenantId,
                draws = draws,
                existingEntries = existingEntries,
                serverNowMillis = serverNowMillis,
                actor = actor,
                finishedRecords = finishedRecords,
                tickets = tenantTickets,
                timeZone = timeZone
            )
            if (toUpsert.isNotEmpty()) {
                val existingIds = existingEntries.map { it.id }.toSet()
                dao.upsertDailyDrawRegistryEntries(toUpsert)
                upsertedCount = toUpsert.size

                val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
                val newlyCreated = toUpsert.filter { it.id !in existingIds }
                newlyGeneratedTodayDraws = newlyCreated.any { it.drawDateKey == todayKey }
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

            // Reconcile master DrawEntity.cajaPaymentStatus ("Estado Caja Corporativa") for all internal corporate draws with sales
            if (isInternal) {
                val latestDraws = dao.observeDrawsByTenant(tenantId).first()
                latestDraws.forEach { draw ->
                    val desiredCajaStatus = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(
                        draw = draw,
                        finishedRecords = finishedRecords,
                        tickets = tenantTickets,
                        timeZone = timeZone
                    )
                    if (draw.cajaPaymentStatus != desiredCajaStatus) {
                        dao.updateDraw(draw.copy(cajaPaymentStatus = desiredCajaStatus))
                    }
                }
            }
        }

        // General daily rule: configure tiered maximum prize caps for all CapMode.DYNAMIC booths
        // automatically each day at the moment daily draws are generated.
        validateAndUpdateDailyDynamicBoothCaps(
            serverNowMillis = serverNowMillis,
            actor = actor,
            timeZone = timeZone,
            forceDailyReset = newlyGeneratedTodayDraws
        )

        // Financial risk management & prevention rule:
        // After the system automatically generates daily draws, aggregate 5 daily matrices of the
        // last 5 days across all internal booths per draw and mark the Top 3 highest average-prize
        // numbers (present across the 5 matrices) as restricted for their corresponding draw.
        evaluateAndApplyDailyFiveDayRiskRestrictions(
            serverNowMillis = serverNowMillis,
            actor = actor,
            timeZone = timeZone,
            forceDailyReset = newlyGeneratedTodayDraws && tenantId == SecurityConstants.TENANT_INTERNAL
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

    data class LocalBoothWinnerDeclarationResult(
        val drawName: String,
        val dateKey: String,
        val winningNumber: String,
        val winningTicketsCount: Int,
        val totalPrizeAmount: Double,
        val wasUpdate: Boolean = false
    )

    /**
     * Allows a Sales Department operator (Seller / Rotator) to register the winning number (`00`–`99`)
     * for a local draw that has recorded non-voided sales in their assigned [booth] on [targetDateMillis].
     * Preserves executive governance: never overwrites a different winning number already declared by
     * Owner/Management or a draw with already-paid winning tickets.
     */
    suspend fun declareBoothLocalWinningNumberForDate(
        actor: UserEntity,
        booth: BoothEntity,
        draw: DrawEntity,
        winningNumber: String,
        targetDateMillis: Long,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<LocalBoothWinnerDeclarationResult> {
        if (!actor.roleEnum.isStandardSeller && actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Sin permisos para registrar números ganadores del puesto.")
            )
        }
        if (booth.tenantId != actor.tenantId || draw.tenantId != actor.tenantId) {
            return Result.failure(
                IllegalStateException("Aislamiento Multi-Tenant: El puesto o sorteo no pertenece a este entorno.")
            )
        }
        val cleanNum = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        if (cleanNum.isBlank() || cleanNum.toIntOrNull() !in 0..99) {
            return Result.failure(IllegalArgumentException("Ingrese un número ganador válido entre 00 y 99."))
        }

        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val targetDayKey = DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis, timeZone)
        if (targetDayKey > todayKey) {
            return Result.failure(
                IllegalArgumentException("No se puede registrar número ganador para una fecha futura ($targetDayKey).")
            )
        }
        if (!DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = draw,
                targetDateKey = targetDayKey,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        ) {
            return Result.failure(
                IllegalStateException(
                    "El sorteo '${draw.name}' (${draw.cutoffTime}) aún está en curso. Solo se puede registrar un número ganador cuando el sorteo local haya finalizado."
                )
            )
        }

        val tenantTickets = dao.observeTicketsByTenant(actor.tenantId).first()
        val boothCodeNorm = booth.boothCode.trim()
        val matchingBoothTickets = tenantTickets.filter { t ->
            if (t.isVoided || t.isPosDraft || t.amount <= 0.0) return@filter false
            val matchesBooth = t.boothId == booth.id ||
                (boothCodeNorm.isNotBlank() && t.boothCode.equals(boothCodeNorm, ignoreCase = true))
            matchesBooth &&
                t.drawId == draw.id &&
                DailyDrawRegistryBuilder.dayKeyOf(t.createdAt, timeZone) == targetDayKey
        }
        val existingSnapshots = dao.getFinishedDrawRecordsByTenant(actor.tenantId)
        val matchingBoothSnapshots = existingSnapshots.filter { rec ->
            rec.boothId == booth.id &&
                rec.drawId == draw.id &&
                rec.shiftDayKey == targetDayKey &&
                rec.totalSold > 0.0
        }
        if (matchingBoothTickets.isEmpty() && matchingBoothSnapshots.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "El puesto '${booth.name}' no registra ventas para el sorteo '${draw.name}' en la fecha $targetDayKey."
                )
            )
        }

        // Do not alter winning number if any winning ticket for this booth/draw/date is already marked PAID with another number
        val paidConflict = matchingBoothTickets.any { t ->
            (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                !t.declaredWinningNumber.isNullOrBlank() &&
                t.declaredWinningNumber.trim().padStart(2, '0') != cleanNum
        }
        if (paidConflict) {
            return Result.failure(
                IllegalStateException(
                    "Ya existen boletos ganadores pagados para '${draw.name}' ($targetDayKey); no se puede cambiar el número ganador."
                )
            )
        }

        val existingDailyEntries = dao.getDailyDrawRegistryByTenant(draw.tenantId)
        val existingEntry = existingDailyEntries.firstOrNull {
            it.id == DailyDrawRegistryBuilder.entryIdFor(draw.id, targetDayKey)
        }
        val previousWinner = existingEntry?.winningNumber?.trim()?.takeIf { it.isNotBlank() }?.padStart(2, '0')
        if (previousWinner != null && previousWinner != cleanNum && existingEntry != null) {
            val declarer = existingEntry.declaredByUserId
                ?.takeIf { it.isNotBlank() }
                ?.let { dao.getUserById(it) }
            if (declarer != null && declarer.roleEnum.isExecutive && !actor.roleEnum.isExecutive) {
                return Result.failure(
                    IllegalStateException(
                        "El sorteo '${draw.name}' ($targetDayKey) ya cuenta con ganador oficial declarado por Gerencia/Dueño (Nº $previousWinner)."
                    )
                )
            }
        }

        val safeMult = draw.payoutMultiplier.coerceAtLeast(1.0)
        val ticketsToUpdate = matchingBoothTickets.mapNotNull { ticket ->
            if (ticket.isPrizePaid || ticket.prizePayoutStatusEnum == PrizePayoutStatus.PAID) {
                return@mapNotNull null
            }
            val normalizedNum = ticket.number.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
            if (normalizedNum == cleanNum) {
                ticket.copy(
                    declaredWinningNumber = cleanNum,
                    prizeAmount = ticket.amount * safeMult,
                    prizePayoutStatus = PrizePayoutStatus.PENDING_PAYOUT.name,
                    isPrizePaid = false,
                    prizePaidAt = null
                )
            } else {
                ticket.copy(
                    declaredWinningNumber = cleanNum,
                    prizeAmount = 0.0,
                    prizePayoutStatus = PrizePayoutStatus.NO_WINNER.name,
                    isPrizePaid = false,
                    prizePaidAt = null
                )
            }
        }
        if (ticketsToUpdate.isNotEmpty()) {
            dao.updateTickets(ticketsToUpdate)
        }

        // Persist DailyDrawRegistry entry so SellerWinnersSearchEngine & payout validation resolve it cleanly
        val dailyEntry = DailyDrawRegistryBuilder.buildDeclaredWinnerEntry(
            draw = draw.copy(winningNumber = cleanNum),
            winningNumber = cleanNum,
            actor = actor,
            existingEntry = existingEntry,
            serverNowMillis = serverNowMillis,
            targetDateMillis = targetDateMillis,
            timeZone = timeZone
        )
        dao.upsertDailyDrawRegistryEntry(dailyEntry)

        // Update or create FinishedDrawRecord snapshots for this booth's shift(s) on (draw, targetDayKey)
        val allUsers = dao.observeUsersByTenant(actor.tenantId).first()
        val usersById = allUsers.associateBy { it.id }
        val ticketsBySeller = matchingBoothTickets.groupBy { it.sellerId }
        val snapshotsToUpsert = mutableListOf<FinishedDrawRecordEntity>()
        val handledSnapshotIds = mutableSetOf<String>()

        matchingBoothSnapshots.forEach { rec ->
            val shiftTickets = ticketsBySeller[rec.sellerId].orEmpty()
            val winningShiftTickets = shiftTickets.filter {
                it.number.filter { ch -> ch.isDigit() }.padStart(2, '0').takeLast(2) == cleanNum
            }
            val winPrize = winningShiftTickets.sumOf { it.amount } * safeMult
            val winCount = winningShiftTickets.size
            snapshotsToUpsert.add(
                rec.copy(
                    payoutMultiplier = safeMult,
                    totalSold = if (shiftTickets.isNotEmpty()) shiftTickets.sumOf { it.amount } else rec.totalSold,
                    playCount = if (shiftTickets.isNotEmpty()) shiftTickets.size else rec.playCount,
                    winningNumber = cleanNum,
                    equivalentPrize = winPrize,
                    winningPlayCount = winCount
                )
            )
            handledSnapshotIds.add(rec.id)
        }

        ticketsBySeller.forEach { (sellerId, shiftTickets) ->
            val snapshotId = "${draw.id}_${booth.id}_${sellerId}_$targetDayKey"
            if (snapshotId in handledSnapshotIds) return@forEach
            val totalSold = shiftTickets.sumOf { it.amount }
            if (totalSold <= 0.0) return@forEach
            val seller = usersById[sellerId]
            val admin = booth.adminId.takeIf { it.isNotBlank() }?.let { usersById[it] }
            val winningShiftTickets = shiftTickets.filter {
                it.number.filter { ch -> ch.isDigit() }.padStart(2, '0').takeLast(2) == cleanNum
            }
            val winPrize = winningShiftTickets.sumOf { it.amount } * safeMult
            val winCount = winningShiftTickets.size
            val allSettled = shiftTickets.all { it.shiftStateEnum == ShiftAccountingState.SETTLED }
            snapshotsToUpsert.add(
                FinishedDrawRecordEntity(
                    id = snapshotId,
                    tenantId = actor.tenantId,
                    drawId = draw.id,
                    drawName = draw.name,
                    drawColorHex = draw.colorHex,
                    cutoffTime = draw.cutoffTime,
                    payoutMultiplier = safeMult,
                    raffleName = booth.raffleName.ifBlank { seller?.assignedRaffleName.orEmpty().ifBlank { "Sin rifa" } },
                    boothId = booth.id,
                    boothName = booth.name,
                    adminId = booth.adminId,
                    adminName = admin?.fullName ?: "Sin asignar",
                    sellerId = sellerId,
                    sellerName = seller?.fullName ?: actor.fullName,
                    sellerRole = seller?.role ?: actor.role,
                    shiftDayKey = targetDayKey,
                    shiftDateMillis = shiftTickets.maxOf { it.createdAt },
                    totalSold = totalSold,
                    playCount = shiftTickets.size,
                    winningNumber = cleanNum,
                    equivalentPrize = winPrize,
                    winningPlayCount = winCount,
                    collectionStatus = if (allSettled) FinishedDrawSnapshotBuilder.STATUS_COLLECTED else FinishedDrawSnapshotBuilder.STATUS_PENDING,
                    cajaPaymentStatus = if (actor.tenantId == SecurityConstants.TENANT_INTERNAL) {
                        CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name
                    } else ""
                )
            )
        }
        if (snapshotsToUpsert.isNotEmpty()) {
            dao.upsertFinishedDrawRecords(snapshotsToUpsert)
        }

        val winningFolios = matchingBoothTickets
            .filter { it.number.filter { c -> c.isDigit() }.padStart(2, '0').takeLast(2) == cleanNum }
            .groupBy { it.ticketFolioUuid }
        val winningTicketsCount = winningFolios.size
        val totalPrizeAmount = winningFolios.values.sumOf { lines -> lines.sumOf { it.amount * safeMult } }

        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "BOOTH_LOCAL_WINNING_NUMBER_DECLARED",
            entityType = "DAILY_DRAW_REGISTRY",
            entityId = dailyEntry.id,
            plainDetails = "Ganador local Nº $cleanNum registrado desde Ganadores (Ventas) por ${actor.fullName} en puesto '${booth.name}' (${booth.displayBoothCode}) para '${draw.name}' fecha $targetDayKey. Boletos ganadores del puesto: $winningTicketsCount • Premio total: C$ ${"%.2f".format(totalPrizeAmount)}."
        )
        return Result.success(
            LocalBoothWinnerDeclarationResult(
                drawName = draw.name,
                dateKey = targetDayKey,
                winningNumber = cleanNum,
                winningTicketsCount = winningTicketsCount,
                totalPrizeAmount = totalPrizeAmount,
                wasUpdate = previousWinner != null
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
        skipDynamicCapRecalc: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault()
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
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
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

        if (tenantId == SecurityConstants.TENANT_INTERNAL && toUpsert.isNotEmpty()) {
            val allAfterUpsert = dao.getFinishedDrawRecordsByTenant(tenantId)
            val existingDaily = dao.getDailyDrawRegistryByTenant(tenantId)
            val dailyUpdates = DailyDrawRegistryBuilder.buildEntriesToUpsert(
                tenantId = tenantId,
                draws = draws,
                existingEntries = existingDaily,
                serverNowMillis = serverNowMillis,
                actor = actor,
                finishedRecords = allAfterUpsert,
                tickets = tickets
            )
            if (dailyUpdates.isNotEmpty()) {
                dao.upsertDailyDrawRegistryEntries(dailyUpdates)
            }
            draws.forEach { draw ->
                val desiredCajaStatus = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(
                    draw = draw,
                    finishedRecords = allAfterUpsert,
                    tickets = tickets
                )
                if (draw.cajaPaymentStatus != desiredCajaStatus) {
                    dao.updateDraw(draw.copy(cajaPaymentStatus = desiredCajaStatus))
                }
            }
        }

        // Note: Dynamic booth maximum prize caps are configured strictly once per day
        // when the system automatically generates the daily draws (`syncDailyDrawRegistry` -> `validateAndUpdateDailyDynamicBoothCaps`).
        return toUpsert.size
    }

    /**
     * General Daily Rule:
     * Executed each day at the moment the system automatically generates the daily draws.
     * Evaluates the average of the last 3 finished sales of each draw for every booth configured
     * with [CapMode.DYNAMIC] and applies the 9-tier maximum prize cap schedule
     * (`5,000 / 6,500 / 8,500 / 9,000 / 10,500 / 12,000 / 15,000 / 18,000 / 50,000`).
     * Resets prior-day temporary expansions to the freshly calculated tiered dynamic caps.
     */
    suspend fun validateAndUpdateDailyDynamicBoothCaps(
        serverNowMillis: Long = System.currentTimeMillis(),
        actor: UserEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault(),
        forceDailyReset: Boolean = false
    ): Int {
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val lastValidatedDay = prefs.preferencesFlow.first().lastDynamicCapValidationDayKey
        val isNewDay = DynamicBoothCapCalculator.isDailyValidationDue(lastValidatedDay, serverNowMillis, timeZone)
        val shouldRunDailyAutoConfig = isNewDay || forceDailyReset

        val allTenants = (
            dao.observeAllTenants().first().map { it.tenantId } +
                dao.observeAllBooths().first().map { it.tenantId } +
                SecurityConstants.TENANT_INTERNAL
            ).filter { it.isNotBlank() }.distinct()

        val allBoothsBefore = dao.observeAllBooths().first()
        // If already ran today and no new daily draws were generated, only migrate legacy non-temporary
        // booths whose stored caps do not yet belong to the 9-tier schedule.
        val hasUnmigratedDynamicBooth = !shouldRunDailyAutoConfig && allBoothsBefore.any { booth ->
            booth.capModeEnum == CapMode.DYNAMIC &&
                !booth.isLimitTemporary &&
                booth.permittedDrawIds.any { drawId ->
                    val cap = booth.drawSalesLimitsMap[drawId]
                    cap == null || cap !in DynamicBoothCapCalculator.VALID_TIER_CAPS
                }
        }
        if (!shouldRunDailyAutoConfig && !hasUnmigratedDynamicBooth) {
            return 0
        }

        // Ensure all finished draw snapshots are archived before evaluating the last 3 sales of each draw
        allTenants.forEach { tId ->
            syncFinishedDrawSnapshots(
                tenantId = tId,
                serverNowMillis = serverNowMillis,
                actor = actor,
                skipDynamicCapRecalc = true,
                timeZone = timeZone
            )
        }

        val allBooths = dao.observeAllBooths().first()
        val drawsByTenant = allTenants.associateWith { dao.observeDrawsByTenant(it).first() }
        val finishedRecordsByTenant = allTenants.associateWith { dao.getFinishedDrawRecordsByTenant(it) }

        val changes = DynamicBoothCapCalculator.evaluateDailyRolloverForAllBooths(
            booths = allBooths,
            drawsByTenant = drawsByTenant,
            finishedRecordsByTenant = finishedRecordsByTenant,
            forceOverrideTemporary = shouldRunDailyAutoConfig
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
                "${eval.drawName}: prom(${eval.sampleCount})=C$${"%.2f".format(eval.averageAmount)} [${DynamicBoothCapCalculator.tierBracketLabel(eval.averageAmount)}] -> tope=C$${"%.2f".format(eval.adjustedDynamicCap)}"
            }
            recordAudit(
                actor = actor,
                tenantId = updatedBooth.tenantId,
                action = "BOOTH_DYNAMIC_CAP_DAILY_UPDATED",
                entityType = "BOOTH",
                entityId = updatedBooth.id,
                plainDetails = "Configuración diaria automática ($todayKey) de Tope Dinámico por rangos en puesto '${updatedBooth.name}': $detailSummary"
            )
        }

        if (shouldRunDailyAutoConfig) {
            prefs.setLastDynamicCapValidationDayKey(todayKey)
            val dynamicTotal = allBooths.count { it.capModeEnum == CapMode.DYNAMIC }
            recordAudit(
                actor = actor,
                tenantId = SecurityConstants.TENANT_INTERNAL,
                action = "DAILY_DYNAMIC_CAP_VALIDATION",
                entityType = "SYSTEM",
                entityId = todayKey,
                plainDetails = "Configuración diaria automática de tope dinámico ejecutada al generar sorteos ($todayKey): $dynamicTotal puesto(s) dinámico(s) evaluado(s), ${changes.size} actualizado(s)."
            )
        }

        return changes.size
    }

    /**
     * Financial Risk Management & Prevention Daily Rule:
     * Executed each day right after the system automatically generates the daily draws.
     * For every draw in the internal system (`SecurityConstants.TENANT_INTERNAL`), builds 5 daily
     * general matrices for the last 5 days summing equivalent prize (`amount * payoutMultiplier`)
     * across ALL internal booths. Any number sold across the 5 daily matrices of the same draw
     * has its 5-day average prize calculated, and strictly the Top 2 highest average-prize numbers
     * for each draw are automatically marked as restricted (`isRestricted = true`, `SOURCE_SYSTEM`).
     *
     * Rules enforced:
     * - Never exceeds 2 system-auto-restricted numbers per draw.
     * - Preserves all numbers manually restricted by the Owner (`SOURCE_OWNER`).
     * - Whenever today's Top 2 favorites differ from yesterday's system-auto-restricted numbers,
     *   yesterday's system-auto-restricted numbers are reverted to normal and replaced by today's Top 2.
     */
    suspend fun evaluateAndApplyDailyFiveDayRiskRestrictions(
        serverNowMillis: Long = System.currentTimeMillis(),
        actor: UserEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault(),
        forceDailyReset: Boolean = false
    ): Int {
        val currentPrefs = prefs.preferencesFlow.first()
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val isNewDay = FiveDayRiskAutoRestrictEngine.isDailyEvaluationDue(
            lastValidatedDayKey = currentPrefs.lastAutoRiskRestrictDayKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        val internalDraws = dao.observeDrawsByTenant(SecurityConstants.TENANT_INTERNAL).first()
        if (internalDraws.isEmpty()) return 0

        val allExistingInternalRules = dao.observeNumberRulesByTenant(SecurityConstants.TENANT_INTERNAL).first()
        val previousAutoPairs = FiveDayRiskAutoRestrictEngine.decodeAutoRestrictedPairs(
            currentPrefs.autoRiskRestrictedPairsCsv
        )
        val rulesByDrawId = allExistingInternalRules.groupBy { it.drawId }
        val prevAutoByDrawId = previousAutoPairs.groupBy({ it.first }, { it.second })

        // Self-heal immediately if any draw currently has > 2 system-auto-restricted numbers
        val hasExcessSystemRestrictions = internalDraws.any { draw ->
            val drawRules = rulesByDrawId[draw.id].orEmpty()
            val prevNums = prevAutoByDrawId[draw.id].orEmpty().toSet()
            val systemCount = drawRules.count { rule ->
                rule.isRestricted && (
                    rule.restrictionSource == NumberRuleEntity.SOURCE_SYSTEM ||
                        (rule.restrictionSource.isBlank() && rule.number.padStart(2, '0') in prevNums)
                    )
            }
            systemCount > FiveDayRiskAutoRestrictEngine.TOP_RESTRICTED_COUNT
        }

        if (!isNewDay && !forceDailyReset && !hasExcessSystemRestrictions) return 0

        val internalTickets = dao.observeTicketsByTenant(SecurityConstants.TENANT_INTERNAL).first()
        val evaluations = FiveDayRiskAutoRestrictEngine.evaluateInternalDraws(
            draws = internalDraws,
            tickets = internalTickets,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        val newAutoPairs = LinkedHashSet<Pair<String, String>>()
        val reconciliations = mutableListOf<Pair<DrawFiveDayRiskEvaluation, DrawAutoRestrictionReconciliation>>()
        var updatedRuleCount = 0

        evaluations.forEach { eval ->
            val reconciliation = FiveDayRiskAutoRestrictEngine.reconcileDailyRulesForDraw(
                evaluation = eval,
                existingDrawRules = rulesByDrawId[eval.drawId].orEmpty(),
                previousAutoNumbers = prevAutoByDrawId[eval.drawId].orEmpty().toSet()
            )
            reconciliation.rulesToUpsert.forEach { rule ->
                dao.upsertNumberRule(rule)
                updatedRuleCount++
            }
            reconciliation.activeSystemAutoNumbers.forEach { num ->
                newAutoPairs.add(eval.drawId to num)
            }
            reconciliations.add(eval to reconciliation)
        }

        prefs.recordAutoRiskRestrictionRun(
            dayKey = todayKey,
            restrictedPairsCsv = FiveDayRiskAutoRestrictEngine.encodeAutoRestrictedPairs(newAutoPairs)
        )

        val auditSummary = reconciliations.joinToString(" | ") { (eval, rec) ->
            val topDesc = if (eval.topTwoAutoRestricted.isEmpty()) {
                "sin números en 5 matrices"
            } else {
                eval.topTwoAutoRestricted.joinToString(", ") { stat ->
                    val originTag = if (stat.number in rec.preservedOwnerNumbers) "Dueño" else "Sistema"
                    "Nº ${stat.number} [$originTag] (prom. C$ ${"%.2f".format(stat.averagePrize5Days)})"
                }
            }
            val revertedDesc = if (rec.revertedToNormalNumbers.isNotEmpty()) {
                " • normalizados ayer: ${rec.revertedToNormalNumbers.joinToString(",")}"
            } else {
                ""
            }
            "${eval.drawName}: Top 2 -> $topDesc$revertedDesc"
        }
        recordAudit(
            actor = actor,
            tenantId = SecurityConstants.TENANT_INTERNAL,
            action = "DAILY_FIVE_DAY_RISK_AUTO_RESTRICT",
            entityType = "NUMBER_RULE",
            entityId = todayKey,
            plainDetails = "Prevención automática de riesgo financiero ($todayKey, máx. 2 automáticos por sorteo / 5 matrices últimos 5 días): $auditSummary"
        )

        return updatedRuleCount
    }

    /**
     * General Dynamic Local Draw Cap rule:
     * For every booth configured with [CapMode.DYNAMIC], calculates the average of the
     * last 3 finished sales of each draw belonging to that booth, maps it to the 9-tier
     * maximum prize cap scale (C$ 5,000 – C$ 50,000), and persists the updated per-draw
     * local caps into [BoothEntity.drawSalesLimitsCsv].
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
                val tier = DynamicBoothCapCalculator.tierBracketLabel(eval.averageAmount)
                "${eval.drawName}: prom(${eval.sampleCount})=C$${"%.2f".format(eval.averageAmount)} [$tier] -> tope=C$${"%.2f".format(eval.adjustedDynamicCap)}"
            }
            recordAudit(
                actor = actor,
                tenantId = tenantId,
                action = "BOOTH_DYNAMIC_CAP_RECALCULATED",
                entityType = "BOOTH",
                entityId = updated.id,
                plainDetails = "Tope dinámico actualizado automáticamente en puesto '${updated.name}' (escala por promedio de últimas 3 ventas): $detailSummary"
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
        physicalPrintEnabled: Boolean,
        qrPrintEnabled: Boolean = true,
        raffleNamePrintEnabled: Boolean = true,
        monthlyRentAmount: Double = 0.0,
        monthlyElectricityAmount: Double = 0.0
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
        if (monthlyRentAmount < 0.0 || monthlyElectricityAmount < 0.0) {
            return Result.failure(IllegalArgumentException("Los gastos mensuales de Alquiler y Energía no pueden ser negativos."))
        }
        val seller = dao.getUserById(assignedSellerId)
            ?: return Result.failure(IllegalArgumentException("Debe asignar un Vendedor/Rotador preexistente en la base de datos."))
        if (seller.tenantId != actor.tenantId) {
            return Result.failure(IllegalStateException("Aislamiento Multi-Tenant: El vendedor no pertenece a este entorno."))
        }
        val sellerBelongsToAdmin = seller.administratorId == actor.id || seller.createdByUserId == actor.id
        if (seller.roleEnum != UserRole.SELLER || !sellerBelongsToAdmin) {
            return Result.failure(
                IllegalStateException(
                    if (seller.roleEnum == UserRole.ROTATOR) {
                        "Regla General: El puesto debe tener asignado un Vendedor titular. Los Rotadores se asignan temporalmente por sorteo y fecha desde la opción 'Asignar Rotador' del puesto."
                    } else {
                        "Normativa: Solo puede asignar puestos a Vendedores asignados o agregados por usted."
                    }
                )
            )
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
            qrPrintEnabled = qrPrintEnabled,
            raffleNamePrintEnabled = raffleNamePrintEnabled,
            isSuspended = false,
            isExternalRental = actor.isExternalRental,
            externalCompanyName = actor.externalCompanyName,
            monthlyRentAmount = monthlyRentAmount.coerceAtLeast(0.0),
            monthlyElectricityAmount = monthlyElectricityAmount.coerceAtLeast(0.0)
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
            plainDetails = "ID Puesto='${booth.boothCode}' | Rifa='${booth.raffleName}' | Puesto='${booth.name}' (${booth.location}) creado por Admin. LogoGuardadoBD=${cleanLogoUri.isNotBlank()}, Vendedor=${seller.username}, LímitePorNúmero=C$ ${"%.2f".format(booth.salesLimit)}, AlquilerMensual=C$ ${"%.2f".format(booth.monthlyRentAmount)}, EnergíaMensual=C$ ${"%.2f".format(booth.monthlyElectricityAmount)}, TopesLocalesSorteos=${resolvedDrawLimits.size}, Clasificación=${if (booth.isExternalRental) "EXTERNO (${booth.externalCompanyName})" else "INTERNO"}"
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
        physicalPrintEnabled: Boolean,
        qrPrintEnabled: Boolean = booth.qrPrintEnabled,
        raffleNamePrintEnabled: Boolean = booth.raffleNamePrintEnabled,
        monthlyRentAmount: Double = booth.monthlyRentAmount,
        monthlyElectricityAmount: Double = booth.monthlyElectricityAmount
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
        if (monthlyRentAmount < 0.0 || monthlyElectricityAmount < 0.0) {
            return Result.failure(IllegalArgumentException("Los gastos mensuales de Alquiler y Energía no pueden ser negativos."))
        }
        if (permittedDrawIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Debe asociar al menos un sorteo al puesto."))
        }
        val seller = dao.getUserById(assignedSellerId)
            ?: return Result.failure(IllegalArgumentException("Debe asignar un Vendedor/Rotador preexistente."))
        val sellerBelongsToAdmin = seller.administratorId == actor.id || seller.createdByUserId == actor.id
        val isKeepingCurrentSeller = seller.id == booth.assignedSellerId
        if (!isKeepingCurrentSeller && seller.roleEnum == UserRole.ROTATOR) {
            return Result.failure(
                IllegalStateException("Regla General: Un puesto solo puede tener como titular a un Vendedor. Para que un Rotador venda en este puesto, utilice 'Asignar Rotador' especificando sorteo(s) y fechas de vigencia.")
            )
        }
        if (!seller.roleEnum.isStandardSeller || (!sellerBelongsToAdmin && !isKeepingCurrentSeller)) {
            return Result.failure(IllegalStateException("Normativa: Solo puede asignar Vendedores asignados o agregados por usted."))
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
            qrPrintEnabled = qrPrintEnabled,
            raffleNamePrintEnabled = raffleNamePrintEnabled,
            isExternalRental = actor.isExternalRental,
            externalCompanyName = actor.externalCompanyName,
            monthlyRentAmount = monthlyRentAmount.coerceAtLeast(0.0),
            monthlyElectricityAmount = monthlyElectricityAmount.coerceAtLeast(0.0)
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
        isSuspended: Boolean,
        qrPrintEnabled: Boolean = booth.qrPrintEnabled,
        raffleNamePrintEnabled: Boolean = booth.raffleNamePrintEnabled
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || booth.adminId != actor.id) {
            return Result.failure(IllegalStateException("Normativa: Únicamente el Administrador propietario puede modificar o suspender puestos."))
        }
        val baseUpdated = booth.copy(
            salesRegime = salesRegime.name,
            capMode = capMode.name,
            physicalPrintEnabled = physicalPrintEnabled,
            qrPrintEnabled = qrPrintEnabled,
            raffleNamePrintEnabled = raffleNamePrintEnabled,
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
            plainDetails = "Puesto '${booth.name}': Régimen ${booth.salesRegime}->${salesRegime.name}, Tope ${booth.capMode}->${capMode.name}, Impresión=$physicalPrintEnabled, ImpresiónQR=$qrPrintEnabled, ImprimirNombreRifa=$raffleNamePrintEnabled, Suspendido=$isSuspended"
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
    ): Result<TicketReceiptResult> = withContext(Dispatchers.IO) {
        executeTicketSaleInternal(
            seller = seller,
            draw = draw,
            booth = booth,
            cart = cart,
            customer = customer,
            customerName = customerName,
            customerPhone = customerPhone,
            paymentMethod = paymentMethod,
            currency = currency,
            useLoyaltyFreeTicket = useLoyaltyFreeTicket,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            targetDrawDateMillis = targetDrawDateMillis
        )
    }

    private suspend fun executeTicketSaleInternal(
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
        val tenantBooths = dao.getBoothsByTenantOnce(seller.tenantId)
        val tenantDrawsById = dao.getDrawsByTenantOnce(seller.tenantId).associateBy { it.id }
        val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(seller.tenantId)
        val authResult = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = draw,
            targetDateKey = effectiveDateKey,
            tenantBooths = tenantBooths,
            assignments = tenantAssignments,
            drawsById = tenantDrawsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            activeSellerBoothSessions = sysPrefs.activeSellerBoothSessions
        )
        if (!authResult.authorized || authResult.booth == null) {
            val reason = authResult.denialReason
                ?: "Acceso denegado: Solo el vendedor asignado al puesto o un rotador con asignación vigente puede vender."
            recordAudit(
                actor = seller,
                tenantId = seller.tenantId,
                action = "POS_SALE_BLOCKED_GENERAL_RULE",
                entityType = "USER",
                entityId = seller.id,
                plainDetails = "Venta bloqueada (Regla General): ${seller.fullName} (${seller.roleEnum.labelEs}) en '${draw.name}' ($effectiveDateDisplay). Motivo: $reason"
            )
            return Result.failure(IllegalStateException(reason))
        }
        val assignedBooth = authResult.booth
        if (cart.isEmpty()) {
            return Result.failure(IllegalArgumentException("Agregue al menos un número al boleto."))
        }

        val rulesMap = dao.getNumberRulesByTenantAndDrawOnce(draw.tenantId, draw.id)
            .associateBy { it.number }

        val (dayStartMs, dayEndMs) = DailyDrawRegistryBuilder.dayBoundsMillis(effectiveSaleMillis, timeZone)
        val existingTickets = dao.getActiveTicketsForDrawInRange(
            tenantId = draw.tenantId,
            drawId = draw.id,
            startMillis = dayStartMs,
            endMillis = dayEndMs
        )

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
                            "Límite por comprador (${customer.uniqueCode}) en números restringidos excedido (${formatNetCordobas(buyerPrevRestricted + cartRestrictedAmt)} / ${formatNetCordobas(draw.maxRestrictedPerBuyer)})."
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
                            "Límite de venta por número en un solo boleto excedido en '${assignedBooth.name}' para el Nº ${line.number} (${formatNetCordobas(ticketNumTotal)} / máx. ${formatNetCordobas(assignedBooth.salesLimit)} por boleto)."
                        )
                    )
                }
                ticketAmountByNumber[line.number] = ticketNumTotal

                // 2. Optional explicit per-number custom override if configured in optical matrix
                val customCap = rulesMap[line.number]?.customCap
                if (customCap != null && customCap > 0.0 && projected > customCap) {
                    return Result.failure(
                        IllegalStateException("Tope manual excedido para el Nº ${line.number}: acumulado ${formatNetCordobas(projected)} supera ${formatNetCordobas(customCap)}.")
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
                        "Tope de premio local del sorteo '${draw.name}' en el puesto '${assignedBooth.name}' excedido para el Nº $badNum: premio equivalente ${formatNetCordobas(projectedBoothEqPrize)} supera el tope local de ${formatNetCordobas(localDrawPrizeCap)} (venta máx. ${formatNetCordobas(maxLocalSalePerNum)} por número a ${draw.payoutMultiplier.toInt()}x)."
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
                    "Tope de pérdida/premio equivalente excedido en '${draw.name}' para el Nº $badNum: premio equivalente acumulado ${formatNetCordobas(projectedEqPrize)} supera el tope máximo de ${formatNetCordobas(draw.maxTotalRiskCap)} (venta máx. ${formatNetCordobas(maxSalePerNumber)} por número a ${draw.payoutMultiplier.toInt()}x)."
                )
            )
        }
        val highValueRuleValidation = RestrictedNumberValidator.validateHighValueCompanionRule(cart)
        if (!highValueRuleValidation.isValid) {
            return Result.failure(IllegalStateException(highValueRuleValidation.message))
        }

        val cappedNumbers = cart.map { it.number }.distinct()
            .map { num -> num to ((volumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
            .filter { (_, eqPrize) -> eqPrize >= draw.maxTotalRiskCap - 0.0001 }

        val activePromos = dao.getActivePromotionsForBoothOnce(assignedBooth.id)
            .map { it.title }

        val physicalPrint = assignedBooth.physicalPrintEnabled
        val folioUuid = UUID.randomUUID().toString()
        val totalAmount = cart.sumOf { it.amount }
        val qrCode = SecurityConstants.generateQrVerificationCode(folioUuid, draw.id, cart.first().number, totalAmount)
        val royaltyCode = if (activePromos.isNotEmpty()) {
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
        if (draw.tenantId == SecurityConstants.TENANT_INTERNAL &&
            totalAmount > 0.0 &&
            draw.cajaPaymentStatus != CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name
        ) {
            dao.updateDraw(draw.copy(cajaPaymentStatus = CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name))
        }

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
                    message = "Nº $hitNum alcanzó el 100% del tope de premio equivalente (${formatNetCordobas(hitEqPrize)} / ${formatNetCordobas(draw.maxTotalRiskCap)}) en ${draw.name}. Ventas adicionales en Nº $hitNum bloqueadas."
                )
            )
            recordAudit(
                actor = seller,
                tenantId = draw.tenantId,
                action = "NUMBER_EQUIVALENT_PRIZE_CAP_REACHED",
                entityType = "DRAW",
                entityId = draw.id,
                plainDetails = "ALERTA CRÍTICA: Nº $hitNum alcanzó el tope de premio equivalente/pérdida máxima (${formatNetCordobas(hitEqPrize)} / ${formatNetCordobas(draw.maxTotalRiskCap)}) en '${draw.name}'."
            )
        }

        // Automated Cash Holding Threshold Check for Supervising Administrator (indexed SQL aggregation)
        if (paymentMethod == PaymentMethod.CASH && !useLoyaltyFreeTicket) {
            val supervisingAdmin = dao.getUserById(assignedBooth.adminId)
            if (supervisingAdmin != null) {
                val adminBoothIds = dao.getAdminBoothIdsOnce(draw.tenantId, supervisingAdmin.id)
                val uncollectedCash = if (adminBoothIds.isEmpty()) {
                    0.0
                } else {
                    dao.sumUncollectedCashForBooths(draw.tenantId, adminBoothIds)
                }
                if (uncollectedCash >= supervisingAdmin.cashHoldingLimit) {
                    val existingAlertCount = dao.countUnresolvedFraudAlertsByCategoryAndSeller(
                        tenantId = draw.tenantId,
                        category = "CASH_THRESHOLD",
                        sellerId = supervisingAdmin.id
                    )
                    if (existingAlertCount == 0) {
                        dao.insertFraudAlert(
                            FraudAnomalyAlertEntity(
                                tenantId = draw.tenantId,
                                boothId = assignedBooth.id,
                                sellerId = supervisingAdmin.id,
                                severity = "HIGH",
                                category = "CASH_THRESHOLD",
                                message = "Umbral de efectivo excedido para Admin ${supervisingAdmin.fullName}: ${formatNetCordobas(uncollectedCash)} / límite ${formatNetCordobas(supervisingAdmin.cashHoldingLimit)}. Requerida entrega a Caja."
                            )
                        )
                    }
                }
            }
        }

        if (seller.roleEnum == UserRole.ROTATOR) {
            syncRotatorAssignmentsLifecycle(
                tenantId = draw.tenantId,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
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
                printQrEnabled = assignedBooth.qrPrintEnabled,
                printRaffleNameEnabled = assignedBooth.raffleNamePrintEnabled,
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

    data class RealTimePosAddResult(
        val draftFolioUuid: String,
        val addedLines: List<TicketSaleEntity>,
        val rejectedItems: List<CartEntryRejection>,
        val activeDraftLines: List<TicketSaleEntity>
    ) {
        val hasRejections: Boolean get() = rejectedItems.isNotEmpty()
        val rejectionSummaryMessage: String?
            get() = if (rejectedItems.isEmpty()) null else rejectedItems.joinToString("\n") { "• ${it.reason}" }
    }

    /**
     * Validates each candidate number + amount in real time against live shift caps, booth local limits,
     * and restricted number directives. Every valid entry is immediately persisted (sold/reserved in real time)
     * under [draftFolioUuid] so its shift cap capacity is consumed immediately and final emission never denies it.
     * Rejected entries are NOT added and their exact reasons are returned for immediate seller feedback.
     */
    suspend fun validateAndSellPosEntriesInRealTime(
        seller: UserEntity,
        draw: DrawEntity,
        booth: BoothEntity?,
        draftFolioUuid: String,
        candidates: List<CartLineItem>,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<RealTimePosAddResult> = withContext(Dispatchers.IO) {
        val sysPrefs = prefs.preferencesFlow.first()
        if (!seller.roleEnum.isStandardSeller) {
            return@withContext Result.failure(IllegalStateException("Normativa POS: La venta de boletos es exclusiva para Vendedores y Rotadores/Suplentes."))
        }
        if (candidates.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Ingrese al menos un número y monto válido."))
        }
        if (draftFolioUuid.isBlank() || dao.countFinalizedTicketsByFolio(draftFolioUuid) > 0) {
            return@withContext Result.failure(
                IllegalStateException("Esta factura ya fue emitida. Inicie una factura nueva para agregar números.")
            )
        }

        val tenantBooths = dao.getBoothsByTenantOnce(seller.tenantId)
        val tenantDraws = dao.getDrawsByTenantOnce(seller.tenantId)
        val liveDraw = tenantDraws.firstOrNull { it.id == draw.id } ?: draw
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(seller.tenantId)
        val authResult = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = liveDraw,
            targetDateKey = todayKey,
            tenantBooths = tenantBooths,
            assignments = tenantAssignments,
            drawsById = tenantDraws.associateBy { it.id },
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            activeSellerBoothSessions = sysPrefs.activeSellerBoothSessions
        )
        if (!authResult.authorized || authResult.booth == null) {
            return@withContext Result.failure(
                IllegalStateException(
                    authResult.denialReason
                        ?: "Acceso denegado: Solo el vendedor asignado al puesto o un rotador con asignación vigente puede vender."
                )
            )
        }
        val assignedBooth = authResult.booth

        val rulesMap = dao.getNumberRulesByTenantAndDrawOnce(liveDraw.tenantId, liveDraw.id)
            .associateBy { it.number }
        val (dayStartMs, dayEndMs) = DailyDrawRegistryBuilder.dayBoundsMillis(serverNowMillis, timeZone)
        val allDrawShiftTickets = dao.getActiveTicketsForDrawInRange(
            tenantId = liveDraw.tenantId,
            drawId = liveDraw.id,
            startMillis = dayStartMs,
            endMillis = dayEndMs
        )

        val currentDraftRows = allDrawShiftTickets
            .filter { it.ticketFolioUuid == draftFolioUuid && it.isPosDraft }
            .sortedBy { it.createdAt }
        val otherShiftTickets = allDrawShiftTickets
            .filter { it.ticketFolioUuid != draftFolioUuid }

        val batchResult = RestrictedNumberValidator.filterAndValidateEntriesForCart(
            currentCart = currentDraftRows.map { CartLineItem(it.number, it.amount) },
            candidates = candidates,
            draw = liveDraw,
            booth = assignedBooth,
            rulesMap = rulesMap,
            existingDrawShiftTickets = otherShiftTickets,
            selectedCustomer = customer,
            globalOperationsPaused = sysPrefs.globalOperationsPaused,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        if (batchResult.addedItems.isEmpty()) {
            return@withContext Result.success(
                RealTimePosAddResult(
                    draftFolioUuid = draftFolioUuid,
                    addedLines = emptyList(),
                    rejectedItems = batchResult.rejectedItems,
                    activeDraftLines = currentDraftRows
                )
            )
        }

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
        val draftQrTag = "${TicketSaleEntity.POS_DRAFT_QR_PREFIX}${draftFolioUuid.take(8).uppercase()}"
        val baseTs = maxOf(serverNowMillis, (currentDraftRows.maxOfOrNull { it.createdAt } ?: 0L) + 1L)

        val newEntities = batchResult.addedItems.mapIndexed { idx, line ->
            TicketSaleEntity(
                ticketFolioUuid = draftFolioUuid,
                tenantId = liveDraw.tenantId,
                drawId = liveDraw.id,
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
                currency = CurrencyCode.NIO.name,
                paymentMethod = paymentMethod.name,
                qrCodeHash = draftQrTag,
                physicalPrinted = false,
                originalPrinted = false,
                shiftState = ShiftAccountingState.ACTIVE_TRANSIT.name,
                isOfflineQueued = seller.isOfflineMode,
                royaltyCode = "",
                isLoyaltyFreeTicket = false,
                createdAt = baseTs + idx
            )
        }
        dao.insertTickets(newEntities)

        Result.success(
            RealTimePosAddResult(
                draftFolioUuid = draftFolioUuid,
                addedLines = newEntities,
                rejectedItems = batchResult.rejectedItems,
                activeDraftLines = currentDraftRows + newEntities
            )
        )
    }

    /**
     * Removes a single real-time reserved line from the active digital POS invoice (releasing its shift cap),
     * preventing removal of a permitted number if remaining restricted lines in the invoice still depend on it.
     */
    suspend fun removeRealTimePosDraftLine(
        actor: UserEntity,
        draw: DrawEntity?,
        booth: BoothEntity?,
        draftFolioUuid: String,
        ticketSaleId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val draftRows = dao.getPosDraftTicketsByFolio(draftFolioUuid)

        val target = draftRows.firstOrNull { it.id == ticketSaleId } ?: return@withContext Result.success(Unit)
        if (actor.roleEnum == UserRole.SELLER) {
            val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(actor.tenantId)
            val tenantDrawsById = dao.getDrawsByTenantOnce(actor.tenantId).associateBy { it.id }
            val draftDateKey = RotatorAssignmentEngine.dayKeyOf(target.createdAt)
            val drawLock = RotatorAssignmentEngine.findSellerDrawDenialByRotator(
                seller = actor,
                boothId = booth?.id ?: target.boothId,
                boothName = booth?.name ?: target.boothName,
                boothPermittedDrawIds = booth?.permittedDrawIds.orEmpty(),
                drawId = target.drawId,
                drawName = draw?.name ?: tenantDrawsById[target.drawId]?.name.orEmpty(),
                targetDateKey = draftDateKey,
                assignments = tenantAssignments,
                drawsById = tenantDrawsById,
                serverNowMillis = System.currentTimeMillis()
            )
            if (drawLock != null) {
                return@withContext Result.failure(IllegalStateException(drawLock.message))
            }
        }
        val remaining = draftRows.filter { it.id != ticketSaleId }

        if (remaining.isNotEmpty() && draw != null && booth?.salesRegimeEnum == SalesRegime.CONDITIONAL) {
            val rulesMap = dao.getNumberRulesByTenantAndDrawOnce(draw.tenantId, draw.id)
                .associateBy { it.number }
            val validation = RestrictedNumberValidator.validateCart(
                remaining.map { CartLineItem(it.number, it.amount) },
                rulesMap
            )
            if (!validation.isValid) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "No se puede quitar el Nº ${target.number} porque otros números restringidos en la factura dependen de él. Quite primero los restringidos. (${validation.message})"
                    )
                )
            }
        }

        dao.deleteTicketById(ticketSaleId)
        Result.success(Unit)
    }

    /**
     * Discards all unfinalized real-time POS draft lines for [draftFolioUuid], immediately releasing shift caps.
     */
    suspend fun discardRealTimePosDraft(draftFolioUuid: String) = withContext(Dispatchers.IO) {
        if (draftFolioUuid.isNotBlank()) {
            dao.deletePosDraftTicketsByFolio(draftFolioUuid)
        }
    }

    /**
     * Synchronizes in-progress checkout metadata (customer, payment method, loyalty toggle) onto persisted
     * `isPosDraft == true` rows so closing and reopening the app restores the complete sale state.
     */
    suspend fun updateRealTimePosDraftMetadata(
        actor: UserEntity,
        draftFolioUuid: String,
        customer: CustomerEntity?,
        customerName: String,
        customerPhone: String,
        paymentMethod: PaymentMethod,
        useLoyaltyFreeTicket: Boolean
    ) = withContext(Dispatchers.IO) {
        if (draftFolioUuid.isBlank()) return@withContext
        val draftRows = dao.getPosDraftTicketsByFolio(draftFolioUuid)
        if (draftRows.isEmpty()) return@withContext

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

        // Skip redundant DB write (which would trigger Room invalidation) if metadata is already identical
        val alreadyMatches = draftRows.all { row ->
            row.customerId == customer?.id &&
                row.customerCode == (customer?.uniqueCode ?: "") &&
                row.paymentMethod == paymentMethod.name &&
                row.isLoyaltyFreeTicket == useLoyaltyFreeTicket &&
                (customer != null || (row.customerNameEnc == encCustomer && row.customerPhoneEnc == encPhone))
        }
        if (alreadyMatches) return@withContext

        val updated = draftRows.map { row ->
            row.copy(
                customerId = customer?.id,
                customerCode = customer?.uniqueCode ?: "",
                customerNameEnc = encCustomer,
                customerPhoneEnc = encPhone,
                paymentMethod = paymentMethod.name,
                isLoyaltyFreeTicket = useLoyaltyFreeTicket
            )
        }
        dao.updateTickets(updated)
    }

    /**
     * Finalizes and emits an active real-time POS digital invoice whose lines were already validated and sold
     * in real time upon adding. Converts the draft rows in place into the official emitted invoice with its
     * cryptographic QR, loyalty updates, alerts, and audit log—never denying for shift caps or restricted rules.
     */
    suspend fun finalizeRealTimePosInvoice(
        seller: UserEntity,
        draw: DrawEntity,
        booth: BoothEntity?,
        draftFolioUuid: String,
        fallbackCart: List<CartLineItem>,
        customer: CustomerEntity?,
        customerName: String,
        customerPhone: String,
        paymentMethod: PaymentMethod,
        currency: CurrencyCode = CurrencyCode.NIO,
        useLoyaltyFreeTicket: Boolean = false,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<TicketReceiptResult> = withContext(Dispatchers.IO) {
        val sysPrefs = prefs.preferencesFlow.first()
        if (!seller.roleEnum.isStandardSeller) {
            return@withContext Result.failure(IllegalStateException("Normativa POS: La venta de boletos es exclusiva para Vendedores y Rotadores/Suplentes."))
        }

        val draftRows = dao.getPosDraftTicketsByFolio(draftFolioUuid)

        if (draftRows.isEmpty()) {
            return@withContext if (fallbackCart.isNotEmpty()) {
                executeTicketSale(
                    seller = seller,
                    draw = draw,
                    booth = booth,
                    cart = fallbackCart,
                    customer = customer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    paymentMethod = paymentMethod,
                    currency = currency,
                    useLoyaltyFreeTicket = useLoyaltyFreeTicket,
                    serverNowMillis = serverNowMillis,
                    timeZone = timeZone
                )
            } else {
                Result.failure(IllegalArgumentException("Agregue al menos un número al boleto."))
            }
        }

        val tenantBooths = dao.getBoothsByTenantOnce(seller.tenantId)
        val tenantDrawsById = dao.getDrawsByTenantOnce(seller.tenantId).associateBy { it.id }
        val todayKeyForAuth = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(seller.tenantId)
        val authResult = RotatorAssignmentEngine.authorizeUserSale(
            user = seller,
            preferredBooth = booth,
            draw = draw,
            targetDateKey = todayKeyForAuth,
            tenantBooths = tenantBooths,
            assignments = tenantAssignments,
            drawsById = tenantDrawsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            activeSellerBoothSessions = sysPrefs.activeSellerBoothSessions
        )
        if (!authResult.authorized || authResult.booth == null) {
            return@withContext Result.failure(
                IllegalStateException(
                    authResult.denialReason
                        ?: "Acceso denegado: Solo el vendedor asignado al puesto o un rotador con asignación vigente puede vender."
                )
            )
        }
        val assignedBooth = authResult.booth

        // General Sales Department Rule: > C$ 40 cannot be sold/printed alone without at least another distinct number >= C$ 40
        val draftCartForRule = draftRows.map { CartLineItem(it.number, it.amount) }
        val highValueRuleValidation = RestrictedNumberValidator.validateHighValueCompanionRule(draftCartForRule)
        if (!highValueRuleValidation.isValid) {
            return@withContext Result.failure(IllegalStateException(highValueRuleValidation.message))
        }

        // Loyalty free ticket eligibility check
        if (useLoyaltyFreeTicket) {
            if (customer == null) {
                return@withContext Result.failure(IllegalArgumentException("Seleccione un cliente registrado para canjear puntos por boleto gratis."))
            }
            if (customer.loyaltyPoints < sysPrefs.loyaltyRedeemThreshold) {
                return@withContext Result.failure(
                    IllegalStateException("Puntos insuficientes (${customer.loyaltyPoints}/${sysPrefs.loyaltyRedeemThreshold} pts requeridos).")
                )
            }
        }

        val effectiveDateKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val effectiveDateDisplay = DailyDrawRegistryBuilder.displayDateOf(serverNowMillis, timeZone)
        val officialCurrency = CurrencyCode.NIO

        val activePromos = dao.getActivePromotionsForBoothOnce(assignedBooth.id)
            .map { it.title }

        val physicalPrint = assignedBooth.physicalPrintEnabled
        val totalAmount = draftRows.sumOf { it.amount }
        val qrCode = SecurityConstants.generateQrVerificationCode(
            draftFolioUuid,
            draw.id,
            draftRows.first().number,
            totalAmount
        )
        val royaltyCode = if (activePromos.isNotEmpty()) {
            "REG-${SecurityConstants.sha256Hex("$draftFolioUuid|$totalAmount").take(6).uppercase()}"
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

        val finalizedEntities = draftRows.mapIndexed { idx, row ->
            row.copy(
                boothId = assignedBooth.id,
                boothCode = assignedBooth.displayBoothCode,
                boothName = assignedBooth.name,
                customerId = customer?.id,
                customerCode = customer?.uniqueCode ?: "",
                customerNameEnc = encCustomer,
                customerPhoneEnc = encPhone,
                currency = officialCurrency.name,
                paymentMethod = paymentMethod.name,
                qrCodeHash = qrCode,
                physicalPrinted = physicalPrint,
                shiftState = ShiftAccountingState.ACTIVE_TRANSIT.name,
                isOfflineQueued = seller.isOfflineMode,
                royaltyCode = royaltyCode,
                isLoyaltyFreeTicket = useLoyaltyFreeTicket,
                createdAt = serverNowMillis + idx
            )
        }
        dao.updateTickets(finalizedEntities)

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
            if (customer.referredByCode.isNotBlank() && customer.totalSpent <= 0.01 && !useLoyaltyFreeTicket) {
                val referrer = dao.getCustomerByReferralCode(customer.referredByCode)
                if (referrer != null) {
                    dao.updateCustomer(referrer.copy(loyaltyPoints = referrer.loyaltyPoints + 20))
                }
            }
        }

        // Check if any finalized number reached 100% of shift max equivalent prize loss cap (indexed range query)
        val (dayStartMs, dayEndMs) = DailyDrawRegistryBuilder.dayBoundsMillis(serverNowMillis, timeZone)
        val allShiftTicketsNow = dao.getActiveTicketsForDrawInRange(
            tenantId = draw.tenantId,
            drawId = draw.id,
            startMillis = dayStartMs,
            endMillis = dayEndMs
        )
        val volumeByNumber = HashMap<String, Double>(allShiftTicketsNow.size)
        for (t in allShiftTicketsNow) {
            volumeByNumber[t.number] = (volumeByNumber[t.number] ?: 0.0) + t.amount
        }
        val cappedNumbers = finalizedEntities.map { it.number }.distinct()
            .map { num -> num to ((volumeByNumber[num] ?: 0.0) * draw.payoutMultiplier) }
            .filter { (_, eqPrize) -> eqPrize >= draw.maxTotalRiskCap - 0.0001 }
        if (cappedNumbers.isNotEmpty()) {
            val (hitNum, hitEqPrize) = cappedNumbers.maxBy { it.second }
            dao.insertFraudAlert(
                FraudAnomalyAlertEntity(
                    tenantId = draw.tenantId,
                    boothId = assignedBooth.id,
                    sellerId = seller.id,
                    severity = "CRITICAL",
                    category = "RISK_CAP",
                    message = "Nº $hitNum alcanzó el 100% del tope de premio equivalente (${formatNetCordobas(hitEqPrize)} / ${formatNetCordobas(draw.maxTotalRiskCap)}) en ${draw.name}. Ventas adicionales en Nº $hitNum bloqueadas."
                )
            )
            recordAudit(
                actor = seller,
                tenantId = draw.tenantId,
                action = "NUMBER_EQUIVALENT_PRIZE_CAP_REACHED",
                entityType = "DRAW",
                entityId = draw.id,
                plainDetails = "ALERTA CRÍTICA: Nº $hitNum alcanzó el tope de premio equivalente/pérdida máxima (${formatNetCordobas(hitEqPrize)} / ${formatNetCordobas(draw.maxTotalRiskCap)}) en '${draw.name}'."
            )
        }

        // Automated Cash Holding Threshold Check for Supervising Administrator (indexed SQL aggregation)
        if (paymentMethod == PaymentMethod.CASH && !useLoyaltyFreeTicket) {
            val supervisingAdmin = dao.getUserById(assignedBooth.adminId)
            if (supervisingAdmin != null) {
                val adminBoothIds = dao.getAdminBoothIdsOnce(draw.tenantId, supervisingAdmin.id)
                val uncollectedCash = if (adminBoothIds.isEmpty()) {
                    0.0
                } else {
                    dao.sumUncollectedCashForBooths(draw.tenantId, adminBoothIds)
                }
                if (uncollectedCash >= supervisingAdmin.cashHoldingLimit) {
                    val existingAlertCount = dao.countUnresolvedFraudAlertsByCategoryAndSeller(
                        tenantId = draw.tenantId,
                        category = "CASH_THRESHOLD",
                        sellerId = supervisingAdmin.id
                    )
                    if (existingAlertCount == 0) {
                        dao.insertFraudAlert(
                            FraudAnomalyAlertEntity(
                                tenantId = draw.tenantId,
                                boothId = assignedBooth.id,
                                sellerId = supervisingAdmin.id,
                                severity = "HIGH",
                                category = "CASH_THRESHOLD",
                                message = "Umbral de efectivo excedido para Admin ${supervisingAdmin.fullName}: ${formatNetCordobas(uncollectedCash)} / límite ${formatNetCordobas(supervisingAdmin.cashHoldingLimit)}. Requerida entrega a Caja."
                            )
                        )
                    }
                }
            }
        }

        if (seller.roleEnum == UserRole.ROTATOR) {
            syncRotatorAssignmentsLifecycle(
                tenantId = draw.tenantId,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }

        recordAudit(
            actor = seller,
            tenantId = draw.tenantId,
            action = "TICKET_SOLD",
            entityType = "TICKET",
            entityId = draftFolioUuid,
            plainDetails = "Venta tiempo real ${paymentMethod.labelEs} (${officialCurrency.symbol}) por ${"%.2f".format(totalAmount)} (${finalizedEntities.size} líneas) en ${draw.name}. Cliente=${customer?.uniqueCode ?: "Anónimo"}, Canje=$useLoyaltyFreeTicket, Impreso=$physicalPrint"
        )

        Result.success(
            TicketReceiptResult(
                folioUuid = draftFolioUuid,
                ticketIds = finalizedEntities.map { it.id },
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
                items = finalizedEntities.map { CartLineItem(it.number, it.amount) },
                totalAmount = if (useLoyaltyFreeTicket) 0.0 else totalAmount,
                currency = officialCurrency,
                paymentMethod = paymentMethod,
                qrVerificationCode = qrCode,
                physicalPrinted = physicalPrint,
                printQrEnabled = assignedBooth.qrPrintEnabled,
                printRaffleNameEnabled = assignedBooth.raffleNamePrintEnabled,
                appliedPromotions = activePromos,
                royaltyCode = royaltyCode,
                isLoyaltyFreeTicket = useLoyaltyFreeTicket,
                reprintCount = 0,
                timestamp = serverNowMillis,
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
        val tenantDrawsById = dao.observeDrawsByTenant(seller.tenantId).first().associateBy { it.id }
        val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(seller.tenantId)

        // Resolve initial booth & enforce General Rule on EVERY selected (draw, date) target
        val resolvedBoothPair = RotatorAssignmentEngine.resolveActiveBoothForUser(
            user = seller,
            tenantBooths = tenantBooths,
            assignments = tenantAssignments,
            drawsById = tenantDrawsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val assignedBooth = tenantBooths.firstOrNull {
            booth != null && it.id == booth.id && (
                (seller.roleEnum == UserRole.SELLER && it.assignedSellerId == seller.id) ||
                    (seller.roleEnum == UserRole.ROTATOR && resolvedBoothPair.first?.id == it.id)
                )
        } ?: resolvedBoothPair.first
            ?: return Result.failure(
                IllegalStateException(
                    if (seller.roleEnum == UserRole.ROTATOR) {
                        "Regla General: Como Rotador/Suplente necesitas una asignación temporal activa de tu Administrador para replicar ventas."
                    } else {
                        "Acceso denegado: No tienes un puesto asignado para replicar ventas."
                    }
                )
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
            val targetAuth = RotatorAssignmentEngine.authorizeUserSale(
                user = seller,
                preferredBooth = assignedBooth,
                draw = freshDraw,
                targetDateKey = targetKey,
                tenantBooths = tenantBooths,
                assignments = tenantAssignments,
                drawsById = tenantDrawsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                activeSellerBoothSessions = sysPrefs.activeSellerBoothSessions
            )
            if (!targetAuth.authorized) {
                return Result.failure(
                    IllegalStateException(
                        targetAuth.denialReason
                            ?: "No autorizado para vender en '${freshDraw.name}' ($targetKey)."
                    )
                )
            }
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

    /**
     * Atomically validates and executes direct multi-draw / future-date sales across one or more
     * independent (draw, date, items) invoice requests, allowing the seller to sell for other active
     * draws today and future dates after today and charge the combined grand total of all invoices.
     */
    suspend fun executeMultiDrawDirectSales(
        seller: UserEntity,
        booth: BoothEntity?,
        invoiceRequests: List<MultiDrawDirectInvoiceRequest>,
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

        // Merge any duplicate (draw, date) keys cleanly and preserve chronological order
        val mergedRequests = invoiceRequests
            .filter { it.items.isNotEmpty() }
            .groupBy { it.selectionKey }
            .values
            .map { group ->
                val first = group.first()
                first.copy(items = group.flatMap { it.items })
            }
            .sortedWith(
                compareBy<MultiDrawDirectInvoiceRequest> { it.targetDateKey }
                    .thenBy { it.draw.cutoffTime }
                    .thenBy { it.draw.name }
            )
        if (mergedRequests.isEmpty()) {
            return Result.failure(IllegalArgumentException("Agregue al menos una factura con números y montos válidos antes de cobrar."))
        }

        val tenantBooths = dao.observeBoothsByTenant(seller.tenantId).first()
        val tenantDrawsById = dao.observeDrawsByTenant(seller.tenantId).first().associateBy { it.id }
        val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(seller.tenantId)

        val resolvedBoothPair = RotatorAssignmentEngine.resolveActiveBoothForUser(
            user = seller,
            tenantBooths = tenantBooths,
            assignments = tenantAssignments,
            drawsById = tenantDrawsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val assignedBooth = tenantBooths.firstOrNull {
            booth != null && it.id == booth.id && (
                (seller.roleEnum == UserRole.SELLER && it.assignedSellerId == seller.id) ||
                    (seller.roleEnum == UserRole.ROTATOR && resolvedBoothPair.first?.id == it.id)
                )
        } ?: resolvedBoothPair.first
            ?: return Result.failure(
                IllegalStateException(
                    if (seller.roleEnum == UserRole.ROTATOR) {
                        "Regla General: Como Rotador/Suplente necesitas una asignación temporal activa de tu Administrador para vender."
                    } else {
                        "Acceso denegado: No tienes un puesto asignado para realizar ventas."
                    }
                )
            )

        if (assignedBooth.isSuspended) {
            return Result.failure(IllegalStateException("El puesto '${assignedBooth.name}' se encuentra suspendido."))
        }

        val allRules = dao.observeNumberRulesByTenant(seller.tenantId).first()
        val allTickets = dao.observeTicketsByTenant(seller.tenantId).first()
        val dailyRegistry = dao.getDailyDrawRegistryByTenant(seller.tenantId)
        val registryByDrawAndDate = dailyRegistry.associateBy { "${it.drawId}|${it.drawDateKey}" }

        // Phase 1: Upfront validation of EVERY requested invoice so zero partial invoices are emitted on failure
        val evaluatedSelections = mutableListOf<ActiveDrawReplicationCandidate>()
        for (req in mergedRequests) {
            val freshDraw = dao.getDrawById(req.draw.id) ?: req.draw
            val effectiveTargetMillis = TicketReplicationEvaluator.resolveEffectiveSaleTimestampForDate(
                targetDateMillis = req.targetDateMillis,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            val targetKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveTargetMillis, timeZone)
            val targetAuth = RotatorAssignmentEngine.authorizeUserSale(
                user = seller,
                preferredBooth = assignedBooth,
                draw = freshDraw,
                targetDateKey = targetKey,
                tenantBooths = tenantBooths,
                assignments = tenantAssignments,
                drawsById = tenantDrawsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                activeSellerBoothSessions = sysPrefs.activeSellerBoothSessions
            )
            if (!targetAuth.authorized) {
                return Result.failure(
                    IllegalStateException(
                        targetAuth.denialReason
                            ?: "No autorizado para vender en '${freshDraw.name}' ($targetKey)."
                    )
                )
            }
            val eval = TicketReplicationEvaluator.evaluateCandidateDraw(
                draw = freshDraw,
                booth = assignedBooth,
                items = req.items,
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

        // Phase 2: Emit each validated (draw, date) sale as a completely independent official invoice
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
            action = if (emittedReceipts.size > 1) "POS_MULTI_DRAW_FUTURE_SALE" else "POS_FUTURE_DRAW_SALE",
            entityType = "TICKET",
            entityId = emittedReceipts.first().folioUuid,
            plainDetails = "Venta directa Multi-Sorteo / Fechas emitida en ${emittedReceipts.size} factura(s) independiente(s) [$drawDateSummary] • Total cobrado C$ ${"%.2f".format(grandTotal)} (${paymentMethod.labelEs}) • #Fac emitidos: $foliosSummary"
        )

        return Result.success(
            MultiDrawSaleReceiptResult(
                sourceFolioUuid = "",
                sourceQrCode = "",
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
                        "Normativa: Existen ${formatNetCordobas(pendingEval.remainingPendingPrizesToDeliver)} en premios Pendientes de Pago (${pendingEval.totalPendingTicketsCount} boleto(s)). Debe requerir este total y entregarlo a Caja junto con la recaudación de los puestos."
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
            HandoverType.CASHIER_TO_MANAGEMENT -> UserRole.MANAGEMENT.name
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
                if (actor.tenantId == SecurityConstants.TENANT_INTERNAL) {
                    dao.markFinishedDrawRecordsPaidToCajaForAdmin(actor.tenantId, actor.id, now)
                }
            } else {
                dao.markFinishedDrawRecordsCollectedForTenant(actor.tenantId)
                if (actor.tenantId == SecurityConstants.TENANT_INTERNAL) {
                    dao.markFinishedDrawRecordsPaidToCajaForTenant(actor.tenantId, now)
                }
            }
            if (actor.tenantId == SecurityConstants.TENANT_INTERNAL) {
                syncDailyDrawRegistry(serverNowMillis = now, tenantId = actor.tenantId, actor = actor)
            }
        } else if (type == HandoverType.MGMT_TO_OWNER || type == HandoverType.CASHIER_TO_MANAGEMENT) {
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

        if (approve && (handover.typeEnum == HandoverType.MGMT_TO_OWNER || handover.typeEnum == HandoverType.CASHIER_TO_MANAGEMENT)) {
            // Automatically deduct periodic fund handover to Management/Owner from Capital Banca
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

    // --- 9B. Manual Temporary Rotator Booth Assignment (Specific Draws & Dates + Automatic Reversion + HR Ledger) ---
    suspend fun assignRotatorToBooth(
        actor: UserEntity,
        booth: BoothEntity,
        rotator: UserEntity,
        allDraws: Boolean,
        selectedDrawId: String? = null,
        selectedDrawIds: List<String> = emptyList(),
        startDateKey: String,
        endDateKey: String,
        ratePerDraw: Double,
        notes: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<RotatorBoothAssignmentEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || booth.adminId != actor.id) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador propietario del puesto puede asignar manualmente un Rotador.")
            )
        }
        if (booth.isSuspended) {
            return Result.failure(IllegalStateException("No se puede asignar un Rotador a un puesto suspendido."))
        }
        if (rotator.roleEnum != UserRole.ROTATOR) {
            return Result.failure(IllegalArgumentException("El usuario seleccionado debe tener rol Rotador / Suplente."))
        }
        val rotatorBelongsToAdmin = rotator.tenantId == actor.tenantId &&
            (rotator.administratorId == actor.id || rotator.createdByUserId == actor.id)
        if (!rotatorBelongsToAdmin) {
            return Result.failure(
                IllegalStateException("Normativa: Solo puede asignar Rotadores registrados bajo su cuenta de Administrador.")
            )
        }
        if (booth.assignedSellerId.isBlank()) {
            return Result.failure(
                IllegalStateException("El puesto '${booth.name}' debe tener un Vendedor titular asignado antes de programar un Rotador.")
            )
        }
        val titularSeller = dao.getUserById(booth.assignedSellerId)
            ?: return Result.failure(IllegalStateException("No se encontró el Vendedor titular del puesto '${booth.name}'."))

        val cleanStart = startDateKey.trim()
        val cleanEnd = endDateKey.trim()
        val todayKey = RotatorAssignmentEngine.dayKeyOf(serverNowMillis, timeZone)
        if (cleanStart.isBlank() || cleanEnd.isBlank() || cleanStart > cleanEnd) {
            return Result.failure(IllegalArgumentException("El rango de fechas de vigencia es inválido (la fecha inicio debe ser menor o igual a la fecha fin)."))
        }
        if (cleanEnd < todayKey) {
            return Result.failure(IllegalArgumentException("No puede programar una asignación temporal de Rotador con fecha fin en el pasado."))
        }
        val dateKeys = RotatorAssignmentEngine.expandDateKeys(cleanStart, cleanEnd, timeZone)
        if (dateKeys.isEmpty()) {
            return Result.failure(IllegalArgumentException("Seleccione al menos una fecha válida de vigencia."))
        }

        val tenantDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(
            dao.observeDrawsByTenant(actor.tenantId).first()
        )
        val drawsById = tenantDraws.associateBy { it.id }
        val boothPermittedDraws = if (booth.permittedDrawIds.isNotEmpty()) {
            tenantDraws.filter { it.id in booth.permittedDrawIds }
        } else {
            tenantDraws
        }
        if (boothPermittedDraws.isEmpty()) {
            return Result.failure(IllegalStateException("El puesto '${booth.name}' no tiene sorteos permitidos configurados."))
        }

        val effectiveSelectedIds = selectedDrawIds
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { listOfNotNull(selectedDrawId?.trim()?.takeIf { it.isNotBlank() }) }
            .distinct()

        val isOnlyToday = cleanStart == todayKey && cleanEnd == todayKey
        val selectableTodayDraws = RotatorAssignmentEngine.filterSelectableDrawsForDates(
            boothDraws = boothPermittedDraws,
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        val requestedAllDraws = allDraws || (effectiveSelectedIds.size == boothPermittedDraws.size && boothPermittedDraws.all { it.id in effectiveSelectedIds })
        val coveredDraws = if (requestedAllDraws) {
            if (isOnlyToday) {
                if (selectableTodayDraws.isEmpty()) {
                    return Result.failure(
                        IllegalStateException("Todos los sorteos de hoy ya finalizaron según la hora oficial del servidor. Seleccione otra fecha para asignar al rotador.")
                    )
                }
                selectableTodayDraws
            } else {
                boothPermittedDraws
            }
        } else {
            val matched = boothPermittedDraws.filter { it.id in effectiveSelectedIds }
            if (matched.isEmpty()) {
                return Result.failure(IllegalArgumentException("Seleccione al menos un sorteo válido autorizado en el puesto '${booth.name}'."))
            }
            if (isOnlyToday) {
                val blockedFinished = matched.filter { d ->
                    RotatorAssignmentEngine.isDrawBlockedForAssignmentDates(d, cleanStart, cleanEnd, serverNowMillis, timeZone)
                }
                if (blockedFinished.isNotEmpty()) {
                    val names = blockedFinished.joinToString(", ") { "${it.name} (${it.cutoffTime})" }
                    return Result.failure(
                        IllegalStateException("No se pueden seleccionar sorteos finalizados para la fecha de hoy: $names.")
                    )
                }
            }
            matched
        }
        val effectiveAllDraws = requestedAllDraws && coveredDraws.size == boothPermittedDraws.size

        // Reject if ALL covered (draw, date) instances are already finished right now
        val hasAtLeastOneOpenOrFutureSlot = dateKeys.any { dKey ->
            coveredDraws.any { d ->
                !RotatorAssignmentEngine.isDrawInstanceFinished(d, dKey, serverNowMillis, timeZone)
            }
        }
        if (!hasAtLeastOneOpenOrFutureSlot) {
            return Result.failure(
                IllegalStateException("Los sorteos y fechas seleccionados ya finalizaron según la hora oficial del servidor. Elija un sorteo aún abierto o una fecha futura.")
            )
        }

        // First expire any stale active assignments so expired ones never block new scheduling
        syncRotatorAssignmentsLifecycle(actor.tenantId, serverNowMillis, timeZone)
        val existingAssignments = dao.getRotatorBoothAssignmentsByTenant(actor.tenantId)
        val tenantBoothsById = dao.observeBoothsByTenant(actor.tenantId).first().associateBy { it.id }

        // Conflict check: strictly deny if rotator is already assigned to another booth (or same booth) on same date(s) & draw(s)
        val conflict = RotatorAssignmentEngine.checkRotatorAssignmentConflicts(
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            targetBooth = booth,
            coveredDraws = coveredDraws,
            dateKeys = dateKeys,
            existingAssignments = existingAssignments,
            drawsById = drawsById,
            boothsById = tenantBoothsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        if (conflict != null) {
            return Result.failure(IllegalStateException(conflict.message))
        }

        val safeRatePerDraw = ratePerDraw.coerceAtLeast(0.0)
        val drawSummaryLabel = when {
            effectiveAllDraws -> "Todos los sorteos (${coveredDraws.joinToString(", ") { it.name }})"
            coveredDraws.size == 1 -> "${coveredDraws.first().name} (${coveredDraws.first().cutoffTime})"
            else -> coveredDraws.joinToString(", ") { "${it.name} (${it.cutoffTime})" }
        }

        val assignment = RotatorBoothAssignmentEntity(
            tenantId = actor.tenantId,
            adminId = actor.id,
            adminName = actor.fullName,
            boothId = booth.id,
            boothCode = booth.displayBoothCode,
            boothName = booth.name,
            previousSellerId = titularSeller.id,
            previousSellerName = titularSeller.fullName,
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            allDraws = effectiveAllDraws,
            targetDrawIdsCsv = coveredDraws.joinToString(",") { it.id },
            targetDrawNames = drawSummaryLabel,
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            ratePerDraw = safeRatePerDraw,
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE,
            notes = notes.trim(),
            createdAt = serverNowMillis,
            completedAt = null
        )
        dao.upsertRotatorBoothAssignment(assignment)

        // Persist one HR non-worked shift row per (draw, date) for titular Seller salary calculation & Rotator earnings
        val shiftRows = mutableListOf<SellerNonWorkedShiftEntity>()
        val drawOrderById = boothPermittedDraws.mapIndexed { idx, d -> d.id to idx }.toMap()
        val boothDrawCount = boothPermittedDraws.size.coerceAtLeast(1)

        dateKeys.forEach { dKey ->
            val dateMillis = RotatorAssignmentEngine.startOfDayMillisForKey(dKey, timeZone)
            coveredDraws.forEach { d ->
                if (RotatorAssignmentEngine.isDrawInstanceFinished(d, dKey, serverNowMillis, timeZone)) {
                    return@forEach
                }
                val drawIdx = drawOrderById[d.id] ?: 0
                val sellerDeduction = RotatorAssignmentEngine.computeSellerShiftWageDeduction(
                    seller = titularSeller,
                    drawOrderIndex = drawIdx,
                    boothDrawCount = boothDrawCount
                )
                val effectiveRotatorRate = if (safeRatePerDraw > 0.0) {
                    safeRatePerDraw
                } else {
                    RotatorAssignmentEngine.suggestDefaultRotatorRatePerDraw(
                        rotator = rotator,
                        titularSeller = titularSeller,
                        drawOrderIndex = drawIdx,
                        boothDrawCount = boothDrawCount
                    )
                }
                shiftRows.add(
                    SellerNonWorkedShiftEntity(
                        id = RotatorAssignmentEngine.shiftRecordId(assignment.id, d.id, dKey),
                        tenantId = actor.tenantId,
                        assignmentId = assignment.id,
                        adminId = actor.id,
                        boothId = booth.id,
                        boothCode = booth.displayBoothCode,
                        boothName = booth.name,
                        sellerId = titularSeller.id,
                        sellerName = titularSeller.fullName,
                        rotatorId = rotator.id,
                        rotatorName = rotator.fullName,
                        drawId = d.id,
                        drawName = d.name,
                        cutoffTime = d.cutoffTime,
                        shiftDateKey = dKey,
                        shiftDateMillis = dateMillis,
                        sellerShiftWageDeduction = sellerDeduction,
                        rotatorRatePerDraw = effectiveRotatorRate,
                        rotatorSalesTotal = 0.0,
                        rotatorTicketCount = 0,
                        rotatorSoldInDraw = false,
                        rotatorEarnedAmount = 0.0,
                        status = SellerNonWorkedShiftEntity.STATUS_SCHEDULED,
                        createdAt = serverNowMillis,
                        updatedAt = serverNowMillis
                    )
                )
            }
        }
        if (shiftRows.isNotEmpty()) {
            dao.upsertSellerNonWorkedShifts(shiftRows)
        }

        val vigenciaLabel = RotatorAssignmentEngine.formatVigenciaRange(cleanStart, cleanEnd)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "ROTATOR_TEMP_ASSIGNED_TO_BOOTH",
            entityType = "ROTATOR_ASSIGNMENT",
            entityId = assignment.id,
            plainDetails = "Rotador ${rotator.fullName} asignado manualmente al puesto '${booth.name}' [${booth.displayBoothCode}] (Titular previo: ${titularSeller.fullName}) • Alcance: $drawSummaryLabel • Vigencia: $vigenciaLabel • ${shiftRows.size} turno(s) guardados en BD para RRHH (Tarifa/sorteo: C$ ${"%.2f".format(safeRatePerDraw)})."
        )
        return Result.success(assignment)
    }

    /**
     * Allows an Administrator to manually end/revert an active Rotator assignment early,
     * immediately restoring the booth to its permanent titular Seller and cancelling only
     * unworked future shifts (preserving any shifts where the Rotator already sold tickets!).
     */
    suspend fun cancelRotatorBoothAssignment(
        actor: UserEntity,
        assignment: RotatorBoothAssignmentEntity,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<Unit> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || assignment.adminId != actor.id) {
            return Result.failure(
                IllegalStateException("Normativa: Únicamente el Administrador propietario puede finalizar esta asignación de Rotador.")
            )
        }
        if (!assignment.isActiveStatus) {
            return Result.failure(IllegalStateException("Esta asignación ya se encuentra finalizada o cancelada."))
        }
        // First sync any sales the rotator already made so covered draws are preserved for RRHH
        syncRotatorAssignmentsLifecycle(assignment.tenantId, serverNowMillis, timeZone)

        val linkedShifts = dao.getSellerNonWorkedShiftsByAssignment(assignment.id)
        val hasSoldShifts = linkedShifts.any { it.rotatorSoldInDraw }
        val updatedShifts = linkedShifts.mapNotNull { shift ->
            if (!shift.rotatorSoldInDraw && !shift.isCancelled) {
                shift.copy(
                    status = SellerNonWorkedShiftEntity.STATUS_CANCELLED,
                    updatedAt = serverNowMillis
                )
            } else {
                null
            }
        }
        if (updatedShifts.isNotEmpty()) {
            dao.upsertSellerNonWorkedShifts(updatedShifts)
        }

        val finalStatus = if (hasSoldShifts) {
            RotatorBoothAssignmentEntity.STATUS_COMPLETED
        } else {
            RotatorBoothAssignmentEntity.STATUS_CANCELLED
        }
        dao.upsertRotatorBoothAssignment(
            assignment.copy(
                status = finalStatus,
                completedAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = assignment.tenantId,
            action = "ROTATOR_ASSIGNMENT_REVERTED_TO_SELLER",
            entityType = "ROTATOR_ASSIGNMENT",
            entityId = assignment.id,
            plainDetails = "Asignación de rotador ${assignment.rotatorName} en puesto '${assignment.boothName}' finalizada manualmente ($finalStatus). Puesto restituido al vendedor titular ${assignment.previousSellerName}."
        )
        return Result.success(Unit)
    }

    /**
     * Synchronizes all Rotator assignments and HR non-worked shift rows for [tenantId]:
     * - Automatically completes expired assignments so booths revert cleanly to their titular Sellers.
     * - Updates rotator sales, ticket counts, sold-draw flags, and per-draw earnings in SQLite.
     */
    suspend fun syncRotatorAssignmentsLifecycle(
        tenantId: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ) {
        if (tenantId.isBlank()) return
        val assignments = dao.getRotatorBoothAssignmentsByTenant(tenantId)
        val existingShifts = dao.getSellerNonWorkedShiftsByTenant(tenantId)
        if (assignments.isEmpty() && existingShifts.isEmpty()) return

        val booths = dao.observeBoothsByTenant(tenantId).first()
        val draws = dao.observeDrawsByTenant(tenantId).first()
        val users = dao.observeUsersByTenant(tenantId).first()
        val tickets = dao.observeTicketsByTenant(tenantId).first()

        val eval = RotatorAssignmentEngine.evaluateLifecycleAndSales(
            assignments = assignments,
            existingShifts = existingShifts,
            booths = booths,
            draws = draws,
            users = users,
            tickets = tickets,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        if (eval.updatedShifts.isNotEmpty()) {
            dao.upsertSellerNonWorkedShifts(eval.updatedShifts)
        }
        if (eval.expiredAssignmentsToComplete.isNotEmpty()) {
            dao.upsertRotatorBoothAssignments(eval.expiredAssignmentsToComplete)
            eval.expiredAssignmentsToComplete.forEach { completed ->
                recordAudit(
                    actor = null,
                    tenantId = tenantId,
                    action = "ROTATOR_ASSIGNMENT_EXPIRED_RESTORED",
                    entityType = "ROTATOR_ASSIGNMENT",
                    entityId = completed.id,
                    plainDetails = "Vigencia cumplida (${RotatorAssignmentEngine.formatVigenciaRange(completed.startDateKey, completed.endDateKey)} • ${completed.targetDrawNames}): el puesto '${completed.boothName}' se reconfiguró automáticamente al vendedor titular ${completed.previousSellerName} tras finalizar turno de ${completed.rotatorName}."
                )
            }
        }
    }

    /**
     * Transfers operating funds from Finanzas de Caja (Capital Banca) into the HR Loan Petty Cash
     * (Fondo para Préstamos) and returns an official printable/PDF debit report.
     */
    suspend fun transferCajaToLoanFund(
        actor: UserEntity,
        tenantId: String,
        amount: Double,
        reason: String = "Fondeo para administración de préstamos RRHH",
        linkedLoanFolio: String = "",
        beneficiaryName: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaToLoanFundDebitReport> {
        if (actor.roleEnum !in listOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.CASHIER, UserRole.ADMINISTRATOR)) {
            return Result.failure(IllegalStateException("Sin permisos para debitar Finanzas de Caja hacia Préstamos."))
        }
        val cleanAmt = HrManagementEngine.roundMoney(amount)
        if (cleanAmt <= 0.0) {
            return Result.failure(IllegalArgumentException("Ingrese un monto válido mayor a C$ 0 para transferir desde Caja."))
        }
        val currentPrefs = prefs.preferencesFlow.first()
        val prevCaja = currentPrefs.capitalBancaBalance
        val prevLoanFund = currentPrefs.loanFundBalance
        if (cleanAmt > prevCaja) {
            return Result.failure(
                IllegalStateException(
                    "Fondos insuficientes en Finanzas de Caja (Disponible: ${formatNetCurrency("C$", prevCaja)}, Solicitado: ${formatNetCurrency("C$", cleanAmt)})."
                )
            )
        }
        val datePart = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone).replace("-", "")
        val folio = "DEB-CAJA-$datePart-${java.util.UUID.randomUUID().toString().take(4).uppercase()}"
        val cleanReason = reason.trim().ifBlank { "Fondeo para administración de préstamos RRHH" }

        prefs.adjustCapitalBanca(-cleanAmt)
        val newLoanFund = prefs.adjustLoanFundBalance(cleanAmt)
        val newCaja = HrManagementEngine.roundMoney((prevCaja - cleanAmt).coerceAtLeast(0.0))

        dao.insertCashierExpense(
            CashierExpenseEntity(
                tenantId = tenantId,
                cashierId = actor.id,
                cashierName = actor.fullName,
                category = "LOAN_FUND_TRANSFER",
                description = "Débito Caja -> Administración de Préstamos RRHH ($folio): $cleanReason" +
                    if (beneficiaryName.isNotBlank()) " • Beneficiario: $beneficiaryName" else "",
                invoiceRef = folio,
                amount = cleanAmt,
                currency = CurrencyCode.NIO.name,
                deductedInHandover = true,
                createdAt = serverNowMillis
            )
        )

        dao.insertHrLoanFundMovement(
            HrLoanFundMovementEntity(
                folioNumber = folio,
                tenantId = tenantId,
                loanId = "",
                loanFolio = linkedLoanFolio,
                userId = actor.id,
                userFullName = beneficiaryName.ifBlank { "Caja General -> Fondo Préstamos" },
                userRole = actor.roleEnum.labelEs,
                movementType = HrLoanFundMovementType.FUND_DEPOSIT_CAJA.name,
                isInflow = true,
                amount = cleanAmt,
                capitalPortion = cleanAmt,
                interestPortion = 0.0,
                balanceAfter = newLoanFund,
                periodLabel = "Fondeo Caja",
                notes = cleanReason,
                actorUserId = actor.id,
                actorName = actor.fullName,
                createdAt = serverNowMillis
            )
        )

        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = "CAJA_DEBIT_TO_LOAN_FUND",
            entityType = "LOAN_FUND",
            entityId = folio,
            plainDetails = "Débito de Finanzas de Caja por ${formatNetCurrency("C$", cleanAmt)} hacia Fondo de Préstamos ($folio). Caja: ${formatNetCurrency("C$", prevCaja)} -> ${formatNetCurrency("C$", newCaja)}. Fondo Préstamos: ${formatNetCurrency("C$", prevLoanFund)} -> ${formatNetCurrency("C$", newLoanFund)}."
        )

        return Result.success(
            CajaToLoanFundDebitReport(
                folioNumber = folio,
                amountDebited = cleanAmt,
                previousCajaBalance = prevCaja,
                newCajaBalance = newCaja,
                previousLoanFundBalance = prevLoanFund,
                newLoanFundBalance = newLoanFund,
                linkedLoanFolio = linkedLoanFolio,
                beneficiaryName = beneficiaryName,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                reason = cleanReason,
                createdAt = serverNowMillis
            )
        )
    }

    /**
     * Sends a persistent debit request from RRHH Préstamos to Departamento de Caja when
     * the loan disbursement exceeds the available HR Loan Fund balance.
     */
    suspend fun createCajaLoanFundDebitRequest(
        actor: UserEntity,
        tenantId: String,
        requestedAmount: Double,
        targetEmployee: UserEntity?,
        reason: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaLoanFundRequestEntity> {
        val cleanAmt = HrManagementEngine.roundMoney(requestedAmount)
        if (cleanAmt <= 0.0) {
            return Result.failure(IllegalArgumentException("Ingrese un monto válido mayor a C$ 0 para solicitar a Caja."))
        }
        val currentPrefs = prefs.preferencesFlow.first()
        val loanFundNow = HrManagementEngine.roundMoney(currentPrefs.loanFundBalance)
        val shortfall = HrManagementEngine.roundMoney((cleanAmt - loanFundNow).coerceAtLeast(0.0))
        val datePart = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone).replace("-", "")
        val folio = "SOL-CAJA-$datePart-${java.util.UUID.randomUUID().toString().take(4).uppercase()}"
        val cleanReason = reason.trim().ifBlank {
            if (targetEmployee != null) {
                "Solicitud de fondeo desde Caja para desembolso de préstamo a ${targetEmployee.fullName}"
            } else {
                "Solicitud de débito desde Departamento de Caja para Fondo de Préstamos RRHH"
            }
        }
        val entity = CajaLoanFundRequestEntity(
            folioNumber = folio,
            tenantId = tenantId,
            requestedByUserId = actor.id,
            requestedByName = actor.fullName,
            requestedByRole = actor.roleEnum.labelEs,
            targetEmployeeId = targetEmployee?.id ?: "",
            targetEmployeeName = targetEmployee?.fullName ?: "",
            targetEmployeeRole = targetEmployee?.roleEnum?.labelEs ?: "",
            requestedAmount = cleanAmt,
            loanFundBalanceAtRequest = loanFundNow,
            shortfallAmount = shortfall,
            reason = cleanReason,
            status = CajaLoanRequestStatus.PENDING.name,
            createdAt = serverNowMillis
        )
        dao.insertCajaLoanFundRequest(entity)
        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = "CAJA_LOAN_DEBIT_REQUESTED",
            entityType = "CAJA_LOAN_REQUEST",
            entityId = folio,
            plainDetails = "Solicitud de débito a Departamento de Caja ($folio) por ${formatNetCurrency("C$", cleanAmt)} (Fondo Préstamos actual: ${formatNetCurrency("C$", loanFundNow)}). Motivo: $cleanReason"
        )
        return Result.success(entity)
    }

    /**
     * Resolves a pending RRHH debit request inside Departamento de Caja:
     * - If approved: debits Caja (Capital Banca), credits HR Loan Fund, logs audit & CashierExpense,
     *   and marks request APPROVED with the generated debit folio.
     * - If rejected: marks request REJECTED with resolutionNote and logs audit.
     */
    suspend fun resolveCajaLoanFundDebitRequest(
        actor: UserEntity,
        requestId: String,
        approve: Boolean,
        decisionNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaToLoanFundDebitReport?> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.HR)) {
            return Result.failure(IllegalStateException("Sin permisos para resolver solicitudes de giro de Caja."))
        }
        val req = dao.getCajaLoanFundRequestById(requestId)
            ?: return Result.failure(IllegalStateException("Solicitud de giro no encontrada."))
        if (req.statusEnum != CajaLoanRequestStatus.PENDING) {
            return Result.failure(IllegalStateException("Esta solicitud ya fue procesada (${req.statusEnum.labelEs})."))
        }

        if (!approve) {
            val cleanNote = decisionNote.trim().ifBlank { "Rechazada desde Departamento de Caja" }
            dao.updateCajaLoanFundRequest(
                req.copy(
                    status = CajaLoanRequestStatus.REJECTED.name,
                    resolvedByUserId = actor.id,
                    resolvedByName = actor.fullName,
                    resolutionNote = cleanNote,
                    resolvedAt = serverNowMillis
                )
            )
            recordAudit(
                actor = actor,
                tenantId = req.tenantId,
                action = "CAJA_LOAN_DEBIT_REJECTED",
                entityType = "CAJA_LOAN_REQUEST",
                entityId = req.folioNumber,
                plainDetails = "Solicitud ${req.folioNumber} por ${formatNetCurrency("C$", req.requestedAmount)} rechazada por ${actor.fullName}. Nota: $cleanNote"
            )
            return Result.success(null)
        }

        val transferReason = buildString {
            append("Giro aprobado (${req.folioNumber}): ")
            append(req.reason)
            if (decisionNote.isNotBlank()) {
                append(" • Nota Caja: ")
                append(decisionNote.trim())
            }
        }
        val transferResult = transferCajaToLoanFund(
            actor = actor,
            tenantId = req.tenantId,
            amount = req.requestedAmount,
            reason = transferReason,
            linkedLoanFolio = req.folioNumber,
            beneficiaryName = req.targetEmployeeName.ifBlank { req.requestedByName },
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val report = transferResult.getOrElse { return Result.failure(it) }
        dao.updateCajaLoanFundRequest(
            req.copy(
                status = CajaLoanRequestStatus.APPROVED.name,
                resolvedByUserId = actor.id,
                resolvedByName = actor.fullName,
                resolutionNote = decisionNote.trim().ifBlank { "Giro efectuado desde Departamento de Caja" },
                linkedDebitFolio = report.folioNumber,
                resolvedAt = serverNowMillis
            )
        )
        return Result.success(report)
    }

    /**
     * Creates and immediately disburses an internal loan from the dedicated HR Loan Fund ("Fondo para Préstamos").
     * Strictly enforces max 1 active/pending loan per user, supports Weekly/Biweekly/Monthly frequency and
     * Interest-Only vs Segmented Amortized mode, and optionally debits Finanzas de Caja if the loan fund is insufficient.
     */
    suspend fun createInternalLoanByHr(
        actor: UserEntity,
        employee: UserEntity,
        principal: Double,
        interestRatePct: Double,
        durationPeriods: Int,
        frequency: LoanPaymentFrequency,
        repaymentMode: LoanRepaymentMode,
        notes: String = "",
        debitCajaIfInsufficient: Boolean = false,
        customCajaTransferAmount: Double = 0.0,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<LoanCreationResult> {
        val allowed = actor.roleEnum in listOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.ADMINISTRATOR)
        if (!allowed) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia, Dueño o Administrador pueden crear préstamos internos."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR) {
            val isLinked = employee.roleEnum.isStandardSeller &&
                (employee.administratorId == actor.id || employee.createdByUserId == actor.id)
            if (!isLinked) {
                return Result.failure(IllegalStateException("Como Administrador solo puede crear préstamos a sus Vendedores/Rotadores vinculados."))
            }
        }
        if (employee.isLiquidated || !employee.isActive) {
            return Result.failure(IllegalStateException("No se puede otorgar préstamo a un usuario inactivo o liquidado."))
        }
        val cleanPrincipal = HrManagementEngine.roundMoney(principal)
        if (cleanPrincipal <= 0.0) {
            return Result.failure(IllegalArgumentException("El monto del préstamo debe ser mayor a C$ 0."))
        }

        // Strict validation: deny more than 1 active/pending loan per user
        val existingActive = allInternalLoans.first().firstOrNull { loan ->
            loan.tenantId == employee.tenantId &&
                loan.employeeId == employee.id &&
                loan.statusEnum != ApprovalStatus.REJECTED &&
                loan.remainingBalance > 0.01
        }
        if (existingActive != null) {
            return Result.failure(
                IllegalStateException(
                    "Denegado: ${employee.fullName} ya tiene un préstamo activo (${existingActive.displayFolio} • Saldo: ${formatNetCurrency("C$", existingActive.remainingBalance)}). No se permite más de 1 préstamo activo por usuario."
                )
            )
        }

        val datePart = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone).replace("-", "")
        val loanFolio = "PREST-$datePart-${java.util.UUID.randomUUID().toString().take(4).uppercase()}"

        val currentPrefs = prefs.preferencesFlow.first()
        var availableLoanFund = currentPrefs.loanFundBalance
        var cajaDebitReport: CajaToLoanFundDebitReport? = null

        if (cleanPrincipal > availableLoanFund) {
            val shortfall = HrManagementEngine.roundMoney(cleanPrincipal - availableLoanFund)
            if (!debitCajaIfInsufficient) {
                return Result.failure(
                    IllegalStateException(
                        "Fondo para préstamos insuficiente (Disponible: ${formatNetCurrency("C$", availableLoanFund)}, Faltante: ${formatNetCurrency("C$", shortfall)}). Active la opción para debitar de Finanzas de Caja y generar el reporte de débito."
                    )
                )
            }
            val transferAmt = HrManagementEngine.roundMoney(
                if (customCajaTransferAmount >= shortfall) customCajaTransferAmount else shortfall
            )
            val transferRes = transferCajaToLoanFund(
                actor = actor,
                tenantId = employee.tenantId,
                amount = transferAmt,
                reason = "Cobertura de fondo insuficiente para préstamo $loanFolio de ${employee.fullName}",
                linkedLoanFolio = loanFolio,
                beneficiaryName = employee.fullName,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            if (transferRes.isFailure) {
                return Result.failure(transferRes.exceptionOrNull() ?: IllegalStateException("No se pudo debitar de Finanzas de Caja."))
            }
            cajaDebitReport = transferRes.getOrNull()
            availableLoanFund = cajaDebitReport?.newLoanFundBalance ?: prefs.preferencesFlow.first().loanFundBalance
        }

        val schedule = HrLoanEngine.computeLoanSchedulePreview(
            principal = cleanPrincipal,
            interestRatePct = interestRatePct,
            durationPeriods = durationPeriods,
            frequency = frequency,
            repaymentMode = repaymentMode
        )

        val balanceAfterDisburse = prefs.adjustLoanFundBalance(-cleanPrincipal)
        val loan = InternalLoanEntity(
            tenantId = employee.tenantId,
            administratorId = employee.administratorId.ifBlank { if (actor.roleEnum == UserRole.ADMINISTRATOR) actor.id else "" },
            employeeId = employee.id,
            employeeName = employee.fullName,
            principalAmount = schedule.principal,
            interestRatePct = schedule.interestRatePct,
            totalInstallments = schedule.durationPeriods,
            remainingBalance = schedule.initialRemainingBalance,
            installmentCapital = schedule.installmentCapital,
            installmentInterest = schedule.installmentInterest,
            status = ApprovalStatus.APPROVED.name,
            approvedByUserId = actor.id,
            createdAt = serverNowMillis,
            folioNumber = loanFolio,
            paymentFrequency = frequency.name,
            repaymentMode = repaymentMode.name,
            durationPeriods = schedule.durationPeriods,
            totalCapitalPaid = 0.0,
            totalInterestPaid = 0.0,
            lastPaymentAt = null,
            notes = notes.trim()
        )
        dao.insertInternalLoan(loan)

        dao.insertHrLoanFundMovement(
            HrLoanFundMovementEntity(
                folioNumber = loanFolio,
                tenantId = employee.tenantId,
                loanId = loan.id,
                loanFolio = loanFolio,
                userId = employee.id,
                userFullName = employee.fullName,
                userRole = employee.roleEnum.labelEs,
                movementType = HrLoanFundMovementType.LOAN_DISBURSEMENT.name,
                isInflow = false,
                amount = cleanPrincipal,
                capitalPortion = cleanPrincipal,
                interestPortion = 0.0,
                balanceAfter = balanceAfterDisburse,
                periodLabel = "${frequency.labelEs} (${schedule.durationPeriods} periodos)",
                notes = "Desembolso préstamo ${repaymentMode.shortLabelEs} al ${schedule.interestRatePct}%" +
                    if (notes.isNotBlank()) " • ${notes.trim()}" else "",
                actorUserId = actor.id,
                actorName = actor.fullName,
                createdAt = serverNowMillis
            )
        )

        recordAudit(
            actor = actor,
            tenantId = employee.tenantId,
            action = "INTERNAL_LOAN_CREATED_DISBURSED",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "Préstamo $loanFolio para ${employee.fullName}: Capital ${formatNetCurrency("C$", cleanPrincipal)}, ${schedule.interestRatePct}%, ${frequency.labelEs} (${schedule.durationPeriods} periodos), ${repaymentMode.shortLabelEs}. Saldo Fondo Préstamos: ${formatNetCurrency("C$", balanceAfterDisburse)}."
        )
        return Result.success(LoanCreationResult(loan = loan, cajaDebitReport = cajaDebitReport))
    }

    suspend fun requestInternalLoan(
        actor: UserEntity,
        employee: UserEntity,
        principal: Double,
        interestRatePct: Double,
        installments: Int
    ): Result<Unit> {
        val res = createInternalLoanByHr(
            actor = actor,
            employee = employee,
            principal = principal,
            interestRatePct = interestRatePct,
            durationPeriods = installments,
            frequency = LoanPaymentFrequency.BIWEEKLY,
            repaymentMode = LoanRepaymentMode.AMORTIZED,
            debitCajaIfInsufficient = false
        )
        return res.map { Unit }
    }

    suspend fun approveInternalLoan(actor: UserEntity, loan: InternalLoanEntity, approve: Boolean): Result<Unit> {
        val allowed = actor.roleEnum in listOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER) ||
            (actor.roleEnum == UserRole.ADMINISTRATOR && loan.administratorId == actor.id)
        if (!allowed) {
            return Result.failure(
                IllegalStateException("Sin permisos para gestionar o desembolsar este préstamo.")
            )
        }
        if (loan.statusEnum != ApprovalStatus.LOCKED_PENDING) {
            return Result.failure(IllegalStateException("Este préstamo ya fue procesado (${loan.statusEnum.labelEs})."))
        }
        val now = System.currentTimeMillis()
        if (approve) {
            val fund = prefs.preferencesFlow.first().loanFundBalance
            if (loan.principalAmount > fund) {
                return Result.failure(IllegalStateException("Liquidez insuficiente en Fondo para Préstamos (Disponible: ${formatNetCurrency("C$", fund)})."))
            }
            val newBal = prefs.adjustLoanFundBalance(-loan.principalAmount)
            val emp = dao.getUserById(loan.employeeId)
            dao.insertHrLoanFundMovement(
                HrLoanFundMovementEntity(
                    folioNumber = loan.displayFolio,
                    tenantId = loan.tenantId,
                    loanId = loan.id,
                    loanFolio = loan.displayFolio,
                    userId = loan.employeeId,
                    userFullName = loan.employeeName,
                    userRole = emp?.roleEnum?.labelEs ?: "",
                    movementType = HrLoanFundMovementType.LOAN_DISBURSEMENT.name,
                    isInflow = false,
                    amount = loan.principalAmount,
                    capitalPortion = loan.principalAmount,
                    interestPortion = 0.0,
                    balanceAfter = newBal,
                    periodLabel = "${loan.frequencyEnum.labelEs} (${loan.effectiveDurationPeriods})",
                    notes = "Desembolso aprobado por ${actor.fullName}",
                    actorUserId = actor.id,
                    actorName = actor.fullName,
                    createdAt = now
                )
            )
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
            plainDetails = "Préstamo ${loan.employeeName} por ${formatNetCurrency("C$", loan.principalAmount)} gestionado por ${actor.fullName} -> ${if (approve) "DESEMBOLSADO" else "CANCELADO"}"
        )
        return Result.success(Unit)
    }

    suspend fun updateLoanTermsByAdmin(
        actor: UserEntity,
        loan: InternalLoanEntity,
        newInterestRatePct: Double,
        newInstallments: Int
    ): Result<Unit> {
        val allowed = actor.roleEnum in listOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER) ||
            (actor.roleEnum == UserRole.ADMINISTRATOR && loan.administratorId == actor.id)
        if (!allowed) {
            return Result.failure(
                IllegalStateException("Sin permisos para modificar los términos de este préstamo.")
            )
        }
        if (loan.statusEnum != ApprovalStatus.LOCKED_PENDING) {
            return Result.failure(IllegalStateException("Solo se pueden ajustar cuotas/interés antes del desembolso."))
        }
        val schedule = HrLoanEngine.computeLoanSchedulePreview(
            principal = loan.principalAmount,
            interestRatePct = newInterestRatePct,
            durationPeriods = newInstallments,
            frequency = loan.frequencyEnum,
            repaymentMode = loan.repaymentModeEnum
        )
        val updated = loan.copy(
            interestRatePct = schedule.interestRatePct,
            totalInstallments = schedule.durationPeriods,
            durationPeriods = schedule.durationPeriods,
            remainingBalance = schedule.initialRemainingBalance,
            installmentCapital = schedule.installmentCapital,
            installmentInterest = schedule.installmentInterest
        )
        dao.updateInternalLoan(updated)
        recordAudit(
            actor = actor,
            tenantId = loan.tenantId,
            action = "INTERNAL_LOAN_TERMS_UPDATED",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "${actor.fullName} ajustó préstamo de ${loan.employeeName}: interés ${loan.interestRatePct}% -> ${schedule.interestRatePct}%, periodos ${loan.effectiveDurationPeriods} -> ${schedule.durationPeriods}."
        )
        return Result.success(Unit)
    }

    /**
     * Records a loan payment (periodic installment, interest-only, capital payment, or full payoff),
     * credits the HR Loan Petty Cash (loanFundBalance), and logs exact capital/interest inflow rows.
     */
    suspend fun recordLoanPayment(
        actor: UserEntity,
        loan: InternalLoanEntity,
        paymentKind: LoanPaymentKind,
        capitalAmount: Double = 0.0,
        interestAmount: Double = 0.0,
        periodLabel: String = "",
        notes: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
        allowAdminCollectionDeduction: Boolean = false
    ): Result<LoanPaymentReceiptData> {
        val allowed = actor.roleEnum in listOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER) ||
            (actor.roleEnum == UserRole.ADMINISTRATOR && (loan.administratorId == actor.id || allowAdminCollectionDeduction)) ||
            (actor.roleEnum == UserRole.CASHIER && allowAdminCollectionDeduction)
        if (!allowed) {
            return Result.failure(IllegalStateException("Sin permisos para registrar pagos en este préstamo."))
        }
        if (loan.statusEnum != ApprovalStatus.APPROVED) {
            return Result.failure(IllegalStateException("Solo se pueden registrar abonos sobre préstamos activos desembolsados."))
        }
        if (loan.remainingBalance <= 0.01) {
            return Result.failure(IllegalStateException("Este préstamo ya se encuentra saldado por completo."))
        }

        val capPaid: Double
        val intPaid: Double
        val newBalance: Double

        if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
            when (paymentKind) {
                LoanPaymentKind.INTEREST_ONLY, LoanPaymentKind.PERIODIC_INSTALLMENT -> {
                    capPaid = 0.0
                    intPaid = HrManagementEngine.roundMoney(
                        if (interestAmount > 0.0) interestAmount else loan.installmentInterest
                    )
                    newBalance = loan.remainingBalance // Interest-only does not reduce principal
                }
                LoanPaymentKind.CAPITAL_ONLY -> {
                    capPaid = HrManagementEngine.roundMoney(capitalAmount.coerceIn(0.0, loan.remainingBalance))
                    intPaid = 0.0
                    newBalance = HrManagementEngine.roundMoney((loan.remainingBalance - capPaid).coerceAtLeast(0.0))
                }
                LoanPaymentKind.FULL_PAYOFF -> {
                    capPaid = HrManagementEngine.roundMoney(loan.remainingBalance)
                    intPaid = HrManagementEngine.roundMoney(interestAmount.coerceAtLeast(0.0))
                    newBalance = 0.0
                }
            }
        } else {
            // AMORTIZED: remainingBalance holds remaining principal + remaining scheduled interest
            when (paymentKind) {
                LoanPaymentKind.PERIODIC_INSTALLMENT -> {
                    val requestedTotal = HrManagementEngine.roundMoney(capitalAmount + interestAmount)
                    if (requestedTotal > 0.005) {
                        val cappedCap = HrManagementEngine.roundMoney(capitalAmount.coerceIn(0.0, loan.remainingBalance))
                        val cappedInt = HrManagementEngine.roundMoney(
                            interestAmount.coerceIn(0.0, (loan.remainingBalance - cappedCap).coerceAtLeast(0.0))
                        )
                        capPaid = cappedCap
                        intPaid = cappedInt
                    } else {
                        val c = loan.installmentCapital.coerceAtMost(loan.remainingBalance)
                        val i = loan.installmentInterest.coerceAtMost((loan.remainingBalance - c).coerceAtLeast(0.0))
                        capPaid = HrManagementEngine.roundMoney(c)
                        intPaid = HrManagementEngine.roundMoney(i)
                    }
                    newBalance = HrManagementEngine.roundMoney((loan.remainingBalance - capPaid - intPaid).coerceAtLeast(0.0))
                }
                LoanPaymentKind.INTEREST_ONLY -> {
                    capPaid = 0.0
                    intPaid = HrManagementEngine.roundMoney(
                        (if (interestAmount > 0.0) interestAmount else loan.installmentInterest)
                            .coerceAtMost(loan.remainingBalance)
                    )
                    newBalance = HrManagementEngine.roundMoney((loan.remainingBalance - intPaid).coerceAtLeast(0.0))
                }
                LoanPaymentKind.CAPITAL_ONLY -> {
                    capPaid = HrManagementEngine.roundMoney(capitalAmount.coerceIn(0.0, loan.remainingBalance))
                    intPaid = 0.0
                    newBalance = HrManagementEngine.roundMoney((loan.remainingBalance - capPaid).coerceAtLeast(0.0))
                }
                LoanPaymentKind.FULL_PAYOFF -> {
                    val pendingPrincipal = (loan.principalAmount - loan.totalCapitalPaid).coerceIn(0.0, loan.remainingBalance)
                    capPaid = HrManagementEngine.roundMoney(pendingPrincipal)
                    intPaid = HrManagementEngine.roundMoney((loan.remainingBalance - capPaid).coerceAtLeast(0.0))
                    newBalance = 0.0
                }
            }
        }

        val totalCollected = HrManagementEngine.roundMoney(capPaid + intPaid)
        if (totalCollected <= 0.005) {
            return Result.failure(IllegalArgumentException("Ingrese un monto de abono válido mayor a C$ 0."))
        }

        val updatedLoan = loan.copy(
            remainingBalance = if (newBalance <= 0.01) 0.0 else newBalance,
            totalCapitalPaid = HrManagementEngine.roundMoney(loan.totalCapitalPaid + capPaid),
            totalInterestPaid = HrManagementEngine.roundMoney(loan.totalInterestPaid + intPaid),
            lastPaymentAt = serverNowMillis
        )
        dao.updateInternalLoan(updatedLoan)

        val isCancelledNow = updatedLoan.remainingBalance <= 0.01
        val datePart = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone).replace("-", "")
        val folioPrefix = if (isCancelledNow) "CANC" else "ABONO"
        val payFolio = "$folioPrefix-$datePart-${java.util.UUID.randomUUID().toString().take(4).uppercase()}"
        val emp = dao.getUserById(loan.employeeId)
        val cleanPeriod = periodLabel.trim().ifBlank {
            if (isCancelledNow) "Cancelación Total del Préstamo" else "Pago ${loan.frequencyEnum.labelEs}"
        }
        val cleanNotes = notes.trim().ifBlank {
            if (isCancelledNow) "Cancelación Total / Préstamo Saldado" else paymentKind.labelEs
        }

        if (capPaid > 0.005) {
            val balAfterCap = prefs.adjustLoanFundBalance(capPaid)
            dao.insertHrLoanFundMovement(
                HrLoanFundMovementEntity(
                    folioNumber = payFolio,
                    tenantId = loan.tenantId,
                    loanId = loan.id,
                    loanFolio = loan.displayFolio,
                    userId = loan.employeeId,
                    userFullName = loan.employeeName,
                    userRole = emp?.roleEnum?.labelEs ?: "",
                    movementType = HrLoanFundMovementType.CAPITAL_PAYMENT.name,
                    isInflow = true,
                    amount = capPaid,
                    capitalPortion = capPaid,
                    interestPortion = 0.0,
                    balanceAfter = balAfterCap,
                    periodLabel = cleanPeriod,
                    notes = cleanNotes,
                    actorUserId = actor.id,
                    actorName = actor.fullName,
                    createdAt = serverNowMillis
                )
            )
        }

        if (intPaid > 0.005) {
            val balAfterInt = prefs.adjustLoanFundBalance(intPaid)
            dao.insertHrLoanFundMovement(
                HrLoanFundMovementEntity(
                    folioNumber = payFolio,
                    tenantId = loan.tenantId,
                    loanId = loan.id,
                    loanFolio = loan.displayFolio,
                    userId = loan.employeeId,
                    userFullName = loan.employeeName,
                    userRole = emp?.roleEnum?.labelEs ?: "",
                    movementType = HrLoanFundMovementType.INTEREST_PAYMENT.name,
                    isInflow = true,
                    amount = intPaid,
                    capitalPortion = 0.0,
                    interestPortion = intPaid,
                    balanceAfter = balAfterInt,
                    periodLabel = cleanPeriod,
                    notes = cleanNotes,
                    actorUserId = actor.id,
                    actorName = actor.fullName,
                    createdAt = serverNowMillis + 1L
                )
            )
        }

        val totalPeriods = updatedLoan.effectiveDurationPeriods
        val paidInstallmentNum: Int? = if (isCancelledNow) {
            totalPeriods
        } else if (updatedLoan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
            val perInt = updatedLoan.installmentInterest.coerceAtLeast(0.01)
            kotlin.math.floor((updatedLoan.totalInterestPaid + 0.01) / perInt).toInt()
                .coerceIn(1, totalPeriods)
        } else {
            val perCuota = updatedLoan.periodicDeductionAmount.coerceAtLeast(0.01)
            kotlin.math.floor((updatedLoan.totalCapitalPaid + updatedLoan.totalInterestPaid + 0.01) / perCuota).toInt()
                .coerceIn(1, totalPeriods)
        }

        recordAudit(
            actor = actor,
            tenantId = loan.tenantId,
            action = if (isCancelledNow) "INTERNAL_LOAN_FULL_CANCELLATION" else "INTERNAL_LOAN_REPAYMENT",
            entityType = "LOAN",
            entityId = loan.id,
            plainDetails = "${actor.fullName} registró ${paymentKind.labelEs} ($payFolio) al préstamo ${loan.displayFolio} de ${loan.employeeName}: Cap ${formatNetCurrency("C$", capPaid)} + Int ${formatNetCurrency("C$", intPaid)}. Saldo restante: ${formatNetCurrency("C$", updatedLoan.remainingBalance)}."
        )
        return Result.success(
            LoanPaymentReceiptData(
                receiptFolio = payFolio,
                loan = updatedLoan,
                employeeName = updatedLoan.employeeName,
                employeeIdNumber = emp?.idNumber.orEmpty(),
                employeeRole = emp?.roleEnum?.labelEs.orEmpty(),
                paymentKind = if (isCancelledNow) LoanPaymentKind.FULL_PAYOFF else paymentKind,
                installmentNumber = paidInstallmentNum,
                totalInstallments = totalPeriods,
                capitalPaid = capPaid,
                interestPaid = intPaid,
                totalPaid = totalCollected,
                previousBalance = loan.remainingBalance,
                newRemainingBalance = updatedLoan.remainingBalance,
                isLoanCancelledPayoff = isCancelledNow,
                periodLabel = cleanPeriod,
                notes = cleanNotes,
                hrActorName = actor.fullName,
                hrActorRole = actor.roleEnum.labelEs,
                paidAtMillis = serverNowMillis
            )
        )
    }

    suspend fun recordLoanRepaymentByAdmin(
        actor: UserEntity,
        loan: InternalLoanEntity,
        paymentAmount: Double
    ): Result<Unit> {
        val isFull = paymentAmount >= (loan.remainingBalance - 0.01) && loan.repaymentModeEnum == LoanRepaymentMode.AMORTIZED
        val kind = when {
            isFull -> LoanPaymentKind.FULL_PAYOFF
            loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY -> LoanPaymentKind.CAPITAL_ONLY
            else -> LoanPaymentKind.PERIODIC_INSTALLMENT
        }
        val intPart = if (kind == LoanPaymentKind.PERIODIC_INSTALLMENT) {
            loan.installmentInterest.coerceAtMost(paymentAmount)
        } else 0.0
        val capPart = (paymentAmount - intPart).coerceAtLeast(0.0)
        return recordLoanPayment(
            actor = actor,
            loan = loan,
            paymentKind = kind,
            capitalAmount = capPart,
            interestAmount = intPart
        ).map { Unit }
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

        val tickets = dao.observeTicketsByTenant(employee.tenantId).first().filter { !it.isVoided && !it.isPosDraft }
        val shifts = allSubstituteShifts.first().filter { it.tenantId == employee.tenantId }
        val nonWorkedShifts = dao.getSellerNonWorkedShiftsByTenant(employee.tenantId).filter { !it.isCancelled }
        val tenantAssignments = dao.getRotatorBoothAssignmentsByTenant(employee.tenantId)
        val tenantBooths = dao.observeBoothsByTenant(employee.tenantId).first()
        val tenantDrawsById = dao.observeDrawsByTenant(employee.tenantId).first().associateBy { it.id }
        val activeLoans = allInternalLoans.first().filter {
            it.employeeId == employee.id && it.status == ApprovalStatus.APPROVED.name && it.remainingBalance > 0.01
        }

        val sellerSales = tickets.filter { it.sellerId == employee.id && !it.isLoyaltyFreeTicket }.sumOf { it.amount }
        val adminBoothIds = tenantBooths.filter { it.adminId == employee.id }.map { it.id }.toSet()
        val adminSales = tickets.filter { it.boothId in adminBoothIds && !it.isLoyaltyFreeTicket }.sumOf { it.amount }

        val rotatorSummary = if (employee.roleEnum == UserRole.ROTATOR) {
            RotatorAssignmentEngine.buildRotatorSummary(
                rotator = employee,
                assignments = tenantAssignments,
                shifts = nonWorkedShifts,
                tickets = tickets,
                drawsById = tenantDrawsById,
                boothsById = tenantBooths.associateBy { it.id },
                serverNowMillis = System.currentTimeMillis()
            )
        } else null

        val sellerNonWorkedSummary = if (employee.roleEnum == UserRole.SELLER) {
            RotatorAssignmentEngine.buildSellerNonWorkedSummary(
                seller = employee,
                shifts = nonWorkedShifts
            )
        } else null

        val commissions = when {
            employee.roleEnum == UserRole.ROTATOR -> 0.0 // Rotator earns strictly by draws sold (tracked in substituteCredits)
            employee.compEnum == CompensationType.PERCENTAGE -> when (employee.roleEnum) {
                UserRole.SELLER -> sellerSales * (employee.commissionPct / 100.0)
                UserRole.ADMINISTRATOR -> adminSales * (employee.commissionPct / 100.0)
                else -> 0.0
            }
            else -> 0.0
        }

        val baseSalary = when {
            employee.roleEnum == UserRole.ROTATOR -> 0.0 // Rotator earns per draw sold, never unearned fixed daily base
            employee.isBiweeklyFixedSalary && employee.biweeklyFixedSalary > 0.0 -> {
                if (daysWorked == 15) employee.biweeklyFixedSalary else (employee.biweeklyFixedSalary / 15.0) * daysWorked
            }
            employee.compEnum == CompensationType.FIXED && !employee.roleEnum.isStandardSeller && employee.monthlyFixedSalary > 0.0 -> {
                if (daysWorked >= 30) employee.monthlyFixedSalary else (employee.monthlyFixedSalary / 30.0) * daysWorked
            }
            employee.compEnum == CompensationType.FIXED -> employee.dailyWage * daysWorked
            else -> 0.0
        }

        val manualShiftDeductions = shifts.filter { it.absentSellerId == employee.id }.sumOf { it.shiftWageAmount }
        val nonWorkedDbDeductions = sellerNonWorkedSummary?.totalWageDeduction ?: 0.0
        val shiftDeductions = manualShiftDeductions + nonWorkedDbDeductions

        val manualSubstituteCredits = shifts.filter { it.rotatorId == employee.id }.sumOf { it.shiftWageAmount }
        val rotatorSoldDrawsCredits = rotatorSummary?.totalEarnedByDrawsSold ?: 0.0
        val substituteCredits = if (employee.roleEnum == UserRole.ROTATOR) {
            rotatorSoldDrawsCredits + manualSubstituteCredits
        } else {
            manualSubstituteCredits
        }

        val goalBonus = if (
            employee.roleEnum != UserRole.ROTATOR &&
            employee.compEnum == CompensationType.FIXED &&
            (sellerSales >= employee.salesGoalTarget || daysWorked >= 6)
        ) {
            employee.goalBonusAmount
        } else 0.0

        val grossEarned = (baseSalary + commissions + substituteCredits + goalBonus - shiftDeductions).coerceAtLeast(0.0)
        // Statutory reserve provisions accumulated into Caja de Prestaciones y Beneficios (only for FIXED non-rotator employees)
        val hasStatutoryAccruals = employee.roleEnum != UserRole.ROTATOR && employee.compEnum == CompensationType.FIXED
        val vacationAccrual = if (hasStatutoryAccruals) grossEarned * 0.0416 else 0.0
        val aguinaldoAccrual = if (hasStatutoryAccruals) grossEarned * 0.0833 else 0.0
        val severanceAccrual = if (hasStatutoryAccruals) grossEarned * 0.0533 else 0.0

        val loanCapDed = activeLoans.sumOf {
            if (it.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) 0.0
            else it.installmentCapital.coerceAtMost(it.remainingBalance)
        }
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

        // Apply internal loan balance reductions & credit HR Loan Petty Cash
        val totalLoanDed = HrManagementEngine.roundMoney(receipt.loanCapitalDeduction + receipt.loanInterestDeduction)
        if (totalLoanDed > 0.005) {
            val now = System.currentTimeMillis()
            val loans = allInternalLoans.first().filter {
                it.employeeId == receipt.employeeId && it.status == ApprovalStatus.APPROVED.name && it.remainingBalance > 0.01
            }
            loans.forEach { loan ->
                val capDed = if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                    0.0
                } else {
                    HrManagementEngine.roundMoney(loan.installmentCapital.coerceAtMost(loan.remainingBalance))
                }
                val intDed = HrManagementEngine.roundMoney(
                    if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                        loan.installmentInterest
                    } else {
                        loan.installmentInterest.coerceAtMost((loan.remainingBalance - capDed).coerceAtLeast(0.0))
                    }
                )
                val newRem = if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                    loan.remainingBalance
                } else {
                    HrManagementEngine.roundMoney((loan.remainingBalance - capDed - intDed).coerceAtLeast(0.0))
                }
                dao.updateInternalLoan(
                    loan.copy(
                        remainingBalance = if (newRem <= 0.01) 0.0 else newRem,
                        totalCapitalPaid = HrManagementEngine.roundMoney(loan.totalCapitalPaid + capDed),
                        totalInterestPaid = HrManagementEngine.roundMoney(loan.totalInterestPaid + intDed),
                        lastPaymentAt = now
                    )
                )
                val movFolio = "REC-${receipt.id.take(6).uppercase()}"
                if (capDed > 0.005) {
                    val balAfter = prefs.adjustLoanFundBalance(capDed)
                    dao.insertHrLoanFundMovement(
                        HrLoanFundMovementEntity(
                            folioNumber = movFolio,
                            tenantId = loan.tenantId,
                            loanId = loan.id,
                            loanFolio = loan.displayFolio,
                            userId = receipt.employeeId,
                            userFullName = receipt.employeeName,
                            userRole = receipt.employeeRole,
                            movementType = HrLoanFundMovementType.CAPITAL_PAYMENT.name,
                            isInflow = true,
                            amount = capDed,
                            capitalPortion = capDed,
                            interestPortion = 0.0,
                            balanceAfter = balAfter,
                            periodLabel = receipt.periodLabel,
                            notes = "Deducción Recibo Nómina ${receipt.id.take(8)} (${receipt.periodLabel})",
                            actorUserId = actor.id,
                            actorName = actor.fullName,
                            createdAt = now
                        )
                    )
                }
                if (intDed > 0.005) {
                    val balAfter = prefs.adjustLoanFundBalance(intDed)
                    dao.insertHrLoanFundMovement(
                        HrLoanFundMovementEntity(
                            folioNumber = movFolio,
                            tenantId = loan.tenantId,
                            loanId = loan.id,
                            loanFolio = loan.displayFolio,
                            userId = receipt.employeeId,
                            userFullName = receipt.employeeName,
                            userRole = receipt.employeeRole,
                            movementType = HrLoanFundMovementType.INTEREST_PAYMENT.name,
                            isInflow = true,
                            amount = intDed,
                            capitalPortion = 0.0,
                            interestPortion = intDed,
                            balanceAfter = balAfter,
                            periodLabel = receipt.periodLabel,
                            notes = "Interés Recibo Nómina ${receipt.id.take(8)} (${receipt.periodLabel})",
                            actorUserId = actor.id,
                            actorName = actor.fullName,
                            createdAt = now + 1L
                        )
                    )
                }
            }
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

    // --- 10. Extended HR Department: User Management, Holidays, Benefit Overrides, Liquidation & Batch Payroll ---

    suspend fun updateUserByHrOrExecutive(
        actor: UserEntity,
        target: UserEntity,
        fullName: String,
        idNumber: String,
        whatsappContact: String,
        role: UserRole,
        compensationType: CompensationType,
        fixedSalaryPeriod: FixedSalaryPeriod,
        commissionPct: Double,
        monthlyFixedSalary: Double,
        biweeklyFixedSalary: Double,
        dailyWage: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        salesGoalTarget: Double,
        cashHoldingLimit: Double,
        isActive: Boolean,
        newStartDateMillis: Long?,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<UserEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden editar usuarios desde el departamento de RRHH."))
        }
        val hrManagedRoles = setOf(UserRole.SELLER, UserRole.ADMINISTRATOR, UserRole.ROTATOR)
        if (target.roleEnum !in hrManagedRoles) {
            return Result.failure(
                IllegalStateException("En RRHH → Usuarios solo se permite gestionar usuarios de tipo Vendedor, Administrador y Rotador.")
            )
        }
        if (role !in hrManagedRoles) {
            return Result.failure(
                IllegalStateException("En RRHH → Usuarios solo se permite asignar los roles Vendedor, Administrador o Rotador.")
            )
        }
        val cleanName = fullName.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre completo es obligatorio."))
        }
        val currentStart = target.effectiveStartDateMillis
        val resolvedStartDate = if (newStartDateMillis != null && newStartDateMillis != currentStart) {
            if (!actor.roleEnum.isExecutive) {
                return Result.failure(
                    IllegalStateException("Restricción: Solo Gerencia y Dueño pueden modificar la Fecha de Inicio del usuario.")
                )
            }
            newStartDateMillis
        } else {
            currentStart
        }

        val cleanIdNum = idNumber.trim()
        val normalizedHrId = normalizeIdNumber(cleanIdNum)
        if (normalizedHrId.isNotEmpty()) {
            val existingById = dao.getUserByNormalizedIdNumber(normalizedHrId, excludeUserId = target.id)
            if (existingById != null) {
                return Result.failure(
                    IllegalArgumentException(
                        "Ya existe otro usuario registrado con el número de cédula '$cleanIdNum' (@${existingById.username} - ${existingById.fullName}). No se permiten cédulas duplicadas."
                    )
                )
            }
        }
        val cleanWhats = whatsappContact.filter { it.isDigit() }
        val updated = target.copy(
            fullName = cleanName,
            idNumber = cleanIdNum,
            whatsappContact = cleanWhats,
            role = role.name,
            compensationType = compensationType.name,
            fixedSalaryPeriod = fixedSalaryPeriod.name,
            commissionPct = commissionPct.coerceIn(0.0, 100.0),
            monthlyFixedSalary = monthlyFixedSalary.coerceAtLeast(0.0),
            biweeklyFixedSalary = biweeklyFixedSalary.coerceAtLeast(0.0),
            dailyWage = dailyWage.coerceAtLeast(0.0),
            shift1Wage = shift1Wage.coerceAtLeast(0.0),
            shift2Wage = shift2Wage.coerceAtLeast(0.0),
            shift3Wage = shift3Wage.coerceAtLeast(0.0),
            goalBonusAmount = goalBonusAmount.coerceAtLeast(0.0),
            salesGoalTarget = salesGoalTarget.coerceAtLeast(0.0),
            cashHoldingLimit = cashHoldingLimit.coerceAtLeast(0.0),
            isActive = isActive,
            startDateMillis = resolvedStartDate
        )

        val diffs = buildList {
            if (target.fullName != updated.fullName) add("Nombre: '${target.fullName}' → '${updated.fullName}'")
            if (target.idNumber != updated.idNumber) add("Cédula: '${target.idNumber}' → '${updated.idNumber}'")
            if (target.whatsappContact != updated.whatsappContact) add("WhatsApp: '${target.whatsappContact}' → '${updated.whatsappContact}'")
            if (target.role != updated.role) add("Rol: ${target.roleEnum.labelEs} → ${updated.roleEnum.labelEs}")
            if (target.compensationType != updated.compensationType || target.fixedSalaryPeriod != updated.fixedSalaryPeriod) {
                add("Pago: ${target.compensationDisplayLabel} → ${updated.compensationDisplayLabel}")
            }
            if (target.monthlyFixedSalary != updated.monthlyFixedSalary) {
                add("Salario Mensual: C$${"%.0f".format(target.monthlyFixedSalary)} → C$${"%.0f".format(updated.monthlyFixedSalary)}")
            }
            if (target.biweeklyFixedSalary != updated.biweeklyFixedSalary) {
                add("Salario Quincenal: C$${"%.0f".format(target.biweeklyFixedSalary)} → C$${"%.0f".format(updated.biweeklyFixedSalary)}")
            }
            if (target.dailyWage != updated.dailyWage) {
                add("Pago Diario: C$${"%.0f".format(target.dailyWage)} → C$${"%.0f".format(updated.dailyWage)}")
            }
            if (target.shift1Wage != updated.shift1Wage || target.shift2Wage != updated.shift2Wage || target.shift3Wage != updated.shift3Wage) {
                add("Turnos: (${"%.0f".format(target.shift1Wage)}/${"%.0f".format(target.shift2Wage)}/${"%.0f".format(target.shift3Wage)}) → (${"%.0f".format(updated.shift1Wage)}/${"%.0f".format(updated.shift2Wage)}/${"%.0f".format(updated.shift3Wage)})")
            }
            if (target.commissionPct != updated.commissionPct) {
                add("Comisión: ${"%.1f".format(target.commissionPct)}% → ${"%.1f".format(updated.commissionPct)}%")
            }
            if (target.isActive != updated.isActive) {
                add("Estado: ${if (target.isActive) "Activo" else "Inactivo"} → ${if (updated.isActive) "Activo" else "Inactivo"}")
            }
            if (currentStart != resolvedStartDate) {
                add("Fecha Inicio: ${HrManagementEngine.displayDateOf(currentStart)} → ${HrManagementEngine.displayDateOf(resolvedStartDate)}")
            }
        }

        dao.updateUser(updated)
        val summary = if (diffs.isEmpty()) "Actualización de ficha sin cambios numéricos." else diffs.joinToString(" • ")
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = updated.tenantId,
                targetUserId = updated.id,
                targetUsername = updated.username,
                targetFullName = updated.fullName,
                targetRole = updated.role,
                changeType = HrChangeType.MODIFIED.name,
                changesSummary = summary,
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = updated.tenantId,
            action = "HR_USER_MODIFIED",
            entityType = "USER",
            entityId = updated.id,
            plainDetails = "RRHH (${actor.fullName}) editó a ${updated.fullName}: $summary"
        )
        return Result.success(updated)
    }

    /**
     * Quick HR action to modify a Seller/Rotator's daily salary (`Salario por Día`) and automatically
     * compute the per-draw equivalent across the 3 main daily draws (Mañana, Tarde, Noche).
     */
    suspend fun updateUserDailyWageByHr(
        actor: UserEntity,
        target: UserEntity,
        newDailyWage: Double,
        customShift1Wage: Double? = null,
        customShift2Wage: Double? = null,
        customShift3Wage: Double? = null,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<UserEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden modificar el salario por día."))
        }
        val cleanDaily = newDailyWage.coerceAtLeast(0.0)
        if (cleanDaily <= 0.0) {
            return Result.failure(IllegalArgumentException("Ingrese un salario por día mayor a C$ 0."))
        }
        val perDrawThird = kotlin.math.round((cleanDaily / 3.0) * 100.0) / 100.0
        val effS1 = customShift1Wage?.takeIf { it > 0.0 } ?: perDrawThird
        val effS2 = customShift2Wage?.takeIf { it > 0.0 } ?: perDrawThird
        val effS3 = customShift3Wage?.takeIf { it > 0.0 }
            ?: (kotlin.math.round((cleanDaily - effS1 - effS2).coerceAtLeast(0.0) * 100.0) / 100.0)
        val effectiveDaily = if (customShift1Wage != null || customShift2Wage != null || customShift3Wage != null) {
            (kotlin.math.round((effS1 + effS2 + effS3) * 100.0) / 100.0).takeIf { it > 0.0 } ?: cleanDaily
        } else {
            cleanDaily
        }

        val updated = target.copy(
            dailyWage = effectiveDaily,
            shift1Wage = effS1,
            shift2Wage = effS2,
            shift3Wage = effS3,
            biweeklyFixedSalary = kotlin.math.round(effectiveDaily * 15.0 * 100.0) / 100.0,
            monthlyFixedSalary = kotlin.math.round(effectiveDaily * 30.0 * 100.0) / 100.0
        )

        dao.updateUser(updated)
        val summary = "Salario por Día: ${formatNetCurrency("C$", target.dailyWage)} → ${formatNetCurrency("C$", updated.dailyWage)} • " +
            "Por sorteo (Mañana/Tarde/Noche): ${formatNetCurrency("C$", effS1)} / ${formatNetCurrency("C$", effS2)} / ${formatNetCurrency("C$", effS3)}"
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = updated.tenantId,
                targetUserId = updated.id,
                targetUsername = updated.username,
                targetFullName = updated.fullName,
                targetRole = updated.role,
                changeType = HrChangeType.MODIFIED.name,
                changesSummary = summary,
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = updated.tenantId,
            action = "HR_DAILY_WAGE_MODIFIED",
            entityType = "USER",
            entityId = updated.id,
            plainDetails = "RRHH (${actor.fullName}) modificó salario diario de ${updated.fullName}: $summary"
        )
        return Result.success(updated)
    }

    suspend fun saveHrHoliday(
        actor: UserEntity,
        tenantId: String,
        existingId: String?,
        dateKey: String,
        name: String,
        payMultiplier: Double,
        appliesToFixedSalary: Boolean,
        notes: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<HrHolidayEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden gestionar días feriados."))
        }
        val cleanKey = dateKey.trim()
        val parsed = HrManagementEngine.parseDateKeyToStartMillis(cleanKey)
            ?: return Result.failure(IllegalArgumentException("Fecha inválida. Use el formato AAAA-MM-DD (ej. 2026-05-01)."))
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingrese el nombre del día feriado."))
        }
        val year = HrManagementEngine.yearOf(parsed)
        val entity = HrHolidayEntity(
            id = existingId ?: java.util.UUID.randomUUID().toString(),
            tenantId = tenantId,
            year = year,
            dateKey = cleanKey,
            name = cleanName,
            payMultiplier = payMultiplier.coerceIn(1.0, 3.0),
            appliesToFixedSalary = appliesToFixedSalary,
            notes = notes.trim(),
            createdByUserId = actor.id,
            createdByName = actor.fullName,
            createdAt = serverNowMillis
        )
        dao.upsertHrHoliday(entity)
        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = "HR_HOLIDAY_SAVED",
            entityType = "HR_HOLIDAY",
            entityId = entity.id,
            plainDetails = "Feriado $cleanKey ($cleanName, ${payMultiplier}x, Fijo=$appliesToFixedSalary) guardado por ${actor.fullName}."
        )
        return Result.success(entity)
    }

    suspend fun deleteHrHoliday(actor: UserEntity, holiday: HrHolidayEntity): Result<Unit> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden eliminar días feriados."))
        }
        dao.deleteHrHolidayById(holiday.id)
        recordAudit(
            actor = actor,
            tenantId = holiday.tenantId,
            action = "HR_HOLIDAY_DELETED",
            entityType = "HR_HOLIDAY",
            entityId = holiday.id,
            plainDetails = "Feriado ${holiday.dateKey} (${holiday.name}) eliminado por ${actor.fullName}."
        )
        return Result.success(Unit)
    }

    suspend fun seedDefaultHrHolidaysForYear(
        actor: UserEntity,
        tenantId: String,
        year: Int,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<Int> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden precargar el calendario de feriados."))
        }
        val existingKeys = allHrHolidays.first()
            .filter { it.tenantId == tenantId && it.year == year }
            .map { it.dateKey }
            .toSet()
        var inserted = 0
        HrManagementEngine.defaultNicaraguaHolidaysForYear(year).forEach { (dateKey, name) ->
            if (dateKey !in existingKeys) {
                dao.upsertHrHoliday(
                    HrHolidayEntity(
                        tenantId = tenantId,
                        year = year,
                        dateKey = dateKey,
                        name = name,
                        payMultiplier = 2.0,
                        appliesToFixedSalary = true,
                        notes = "Feriado nacional precargado ($year)",
                        createdByUserId = actor.id,
                        createdByName = actor.fullName,
                        createdAt = serverNowMillis
                    )
                )
                inserted++
            }
        }
        return Result.success(inserted)
    }

    suspend fun saveHrBenefitOverride(
        actor: UserEntity,
        targetUser: UserEntity,
        year: Int,
        aguinaldoOverride: Double?,
        vacacionesOverride: Double?,
        vacacionesDaysTaken: Double,
        notes: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<HrBenefitOverrideEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden editar aguinaldo y vacaciones."))
        }
        val existing = dao.getHrBenefitOverride(targetUser.tenantId, targetUser.id, year)
        val entity = HrBenefitOverrideEntity(
            id = existing?.id ?: java.util.UUID.randomUUID().toString(),
            tenantId = targetUser.tenantId,
            userId = targetUser.id,
            year = year,
            aguinaldoOverrideAmount = aguinaldoOverride?.coerceAtLeast(0.0),
            vacacionesOverrideAmount = vacacionesOverride?.coerceAtLeast(0.0),
            vacacionesDaysTaken = vacacionesDaysTaken.coerceAtLeast(0.0),
            notes = notes.trim(),
            updatedByUserId = actor.id,
            updatedByName = actor.fullName,
            updatedAt = serverNowMillis
        )
        dao.upsertHrBenefitOverride(entity)
        val summary = "Año $year • Aguinaldo: ${aguinaldoOverride?.let { formatNetCurrency("C$", it) } ?: "Auto"} • Vacaciones: ${vacacionesOverride?.let { formatNetCurrency("C$", it) } ?: "Auto"} • Días tomados: ${"%.1f".format(vacacionesDaysTaken)}${if (notes.isNotBlank()) " • Nota: ${notes.trim()}" else ""}"
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = targetUser.tenantId,
                targetUserId = targetUser.id,
                targetUsername = targetUser.username,
                targetFullName = targetUser.fullName,
                targetRole = targetUser.role,
                changeType = HrChangeType.BENEFITS_EDITED.name,
                changesSummary = summary,
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = targetUser.tenantId,
            action = "HR_BENEFITS_EDITED",
            entityType = "USER",
            entityId = targetUser.id,
            plainDetails = "Edición de prestaciones para ${targetUser.fullName}: $summary"
        )
        return Result.success(entity)
    }

    suspend fun executeContractLiquidation(
        actor: UserEntity,
        preview: HrLiquidationPreview,
        notes: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<HrContractLiquidationEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden ejecutar liquidaciones de contrato."))
        }
        val target = preview.user
        if (target.roleEnum == UserRole.OWNER) {
            return Result.failure(IllegalStateException("No se puede liquidar la cuenta del Dueño."))
        }
        if (target.isLiquidated) {
            return Result.failure(IllegalStateException("${target.fullName} ya se encuentra liquidado y dado de baja."))
        }

        val datePart = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone).replace("-", "")
        val suffix = java.util.UUID.randomUUID().toString().take(4).uppercase()
        val folio = "LIQ-$datePart-$suffix"

        val record = HrContractLiquidationEntity(
            folioNumber = folio,
            tenantId = target.tenantId,
            userId = target.id,
            username = target.username,
            userFullName = target.fullName,
            userIdNumber = target.idNumber,
            userWhatsapp = target.whatsappContact,
            userRole = target.role,
            compensationType = target.compensationType,
            boothName = preview.boothName,
            hireDateMillis = preview.hireDateMillis,
            terminationDateMillis = preview.terminationDateMillis,
            seniorityDays = preview.seniorityDays,
            motive = preview.motive.name,
            pendingSalaryAmount = preview.pendingSalaryAmount,
            holidayPayAmount = preview.holidayPayAmount,
            aguinaldoAmount = preview.aguinaldoAmount,
            vacacionesAmount = preview.vacacionesAmount,
            indemnizacionAmount = preview.indemnizacionAmount,
            loanDeductionAmount = preview.loanDeductionAmount,
            otherDeductionsAmount = preview.otherDeductionsAmount,
            grossLiquidationTotal = preview.grossLiquidationTotal,
            netLiquidationTotal = preview.netLiquidationTotal,
            notes = notes.trim(),
            processedByUserId = actor.id,
            processedByName = actor.fullName,
            processedByRole = actor.roleEnum.labelEs,
            createdAt = serverNowMillis
        )

        dao.upsertHrContractLiquidation(record)

        // 1) Deactivate & mark user as liquidated (excludes from future Payroll runs, never deleted!)
        dao.updateUser(
            target.copy(
                isActive = false,
                isLiquidated = true,
                liquidatedAt = preview.terminationDateMillis,
                assignedBoothId = "",
                assignedBoothName = ""
            )
        )

        // Free any booth assigned to this seller
        val tenantBooths = dao.observeBoothsByTenant(target.tenantId).first()
        tenantBooths.filter { it.assignedSellerId == target.id }.forEach { b ->
            dao.updateBooth(b.copy(assignedSellerId = ""))
        }

        // 2) Modify PRÉSTAMOS: apply exact loan cancellation discount sequentially across active approved loans
        var remainingLoanCredit = preview.loanDeductionAmount.coerceAtLeast(0.0)
        var loansTouchedCount = 0
        var loansFullyCancelledCount = 0
        if (remainingLoanCredit > 0.01) {
            val activeLoans = allInternalLoans.first()
                .filter {
                    it.tenantId == target.tenantId &&
                        it.employeeId == target.id &&
                        it.status == ApprovalStatus.APPROVED.name &&
                        it.remainingBalance > 0.01
                }
                .sortedBy { it.createdAt }
            for (loan in activeLoans) {
                if (remainingLoanCredit <= 0.01) break
                val applied = remainingLoanCredit.coerceAtMost(loan.remainingBalance)
                val newBalance = HrManagementEngine.roundMoney((loan.remainingBalance - applied).coerceAtLeast(0.0))
                val isFullyPaid = newBalance <= 0.01
                dao.updateInternalLoan(
                    loan.copy(
                        remainingBalance = if (isFullyPaid) 0.0 else newBalance,
                        installmentCapital = if (isFullyPaid) 0.0 else loan.installmentCapital.coerceAtMost(newBalance),
                        installmentInterest = if (isFullyPaid) 0.0 else loan.installmentInterest,
                        totalCapitalPaid = HrManagementEngine.roundMoney(loan.totalCapitalPaid + applied),
                        lastPaymentAt = serverNowMillis
                    )
                )
                val balAfterLiqLoan = prefs.adjustLoanFundBalance(applied)
                dao.insertHrLoanFundMovement(
                    HrLoanFundMovementEntity(
                        folioNumber = folio,
                        tenantId = target.tenantId,
                        loanId = loan.id,
                        loanFolio = loan.displayFolio,
                        userId = target.id,
                        userFullName = target.fullName,
                        userRole = target.roleEnum.labelEs,
                        movementType = HrLoanFundMovementType.LIQUIDATION_RECOVERY.name,
                        isInflow = true,
                        amount = applied,
                        capitalPortion = applied,
                        interestPortion = 0.0,
                        balanceAfter = balAfterLiqLoan,
                        periodLabel = "Liquidación $folio",
                        notes = "Cancelación de préstamo en liquidación de contrato $folio",
                        actorUserId = actor.id,
                        actorName = actor.fullName,
                        createdAt = serverNowMillis
                    )
                )
                remainingLoanCredit = HrManagementEngine.roundMoney((remainingLoanCredit - applied).coerceAtLeast(0.0))
                loansTouchedCount++
                if (isFullyPaid) loansFullyCancelledCount++
            }
        }

        // 3) Modify FONDO DE LIQUIDACIÓN & CAJA:
        // - Statutory benefits (Aguinaldo + Vacaciones + Indemnización) are deducted from Fondo de Liquidaciones.
        // - Pending unpaid salary/holidays minus deductions reconciles operating Caja (Capital Banca),
        //   ensuring delta(FondoLiquidacion) + delta(Caja) == -netLiquidationTotal.
        val paidFromBenefitsFund = HrManagementEngine.roundMoney(
            preview.aguinaldoAmount + preview.vacacionesAmount + preview.indemnizacionAmount
        )
        if (paidFromBenefitsFund > 0.0) {
            prefs.adjustBenefitsReserve(-paidFromBenefitsFund)
        }
        val operatingCajaOutflow = HrManagementEngine.roundMoney(
            (preview.pendingSalaryAmount + preview.holidayPayAmount) -
                preview.loanDeductionAmount -
                preview.otherDeductionsAmount
        )
        if (kotlin.math.abs(operatingCajaOutflow) > 0.005) {
            prefs.adjustCapitalBanca(-operatingCajaOutflow)
        }
        // Register official Caja disbursement entry for full financial traceability
        if (preview.netLiquidationTotal > 0.0) {
            dao.insertCashierExpense(
                CashierExpenseEntity(
                    tenantId = target.tenantId,
                    cashierId = actor.id,
                    cashierName = actor.fullName,
                    category = "LIQUIDATION",
                    description = "Liquidación contrato $folio • ${target.fullName} (${target.roleEnum.labelEs}) • Fondo Liq.: ${formatNetCurrency("C$", paidFromBenefitsFund)} • Préstamos desc.: ${formatNetCurrency("C$", preview.loanDeductionAmount)}",
                    invoiceRef = folio,
                    amount = preview.netLiquidationTotal,
                    currency = CurrencyCode.NIO.name,
                    deductedInHandover = true,
                    createdAt = serverNowMillis
                )
            )
        }

        // 4) Modify NÓMINA DEL SISTEMA:
        // - Close any pending/approved individual payroll receipts for this employee so they cannot be double-paid.
        // - Record official closing PayrollReceiptEntity ("Liquidación Final") in Nómina with full breakdown.
        val openReceipts = dao.observeAllPayrollReceipts().first()
            .filter {
                it.tenantId == target.tenantId &&
                    it.employeeId == target.id &&
                    it.statusEnum != PayrollStatus.LIQUIDADO
            }
        openReceipts.forEach { pendingRec ->
            dao.updatePayrollReceipt(
                pendingRec.copy(
                    status = PayrollStatus.LIQUIDADO.name,
                    periodLabel = "${pendingRec.periodLabel} (Cerrado por $folio)",
                    approvedByUserId = actor.id
                )
            )
        }
        dao.insertPayrollReceipt(
            PayrollReceiptEntity(
                tenantId = target.tenantId,
                employeeId = target.id,
                employeeName = target.fullName,
                employeeRole = target.role,
                paidByRole = actor.role,
                periodLabel = "Liquidación Final ($folio)",
                drawScopeKey = "LIQ_${HrManagementEngine.dayKeyOf(preview.terminationDateMillis, timeZone)}",
                daysWorked = preview.unpaidDaysCount.coerceAtLeast(1),
                baseSalary = preview.pendingSalaryAmount,
                commissions = 0.0,
                shiftDeductions = 0.0,
                substituteCredits = 0.0,
                holidayAndBonus = preview.holidayPayAmount,
                vacationAccrual = preview.vacacionesAmount,
                aguinaldoAccrual = preview.aguinaldoAmount,
                severanceAccrual = preview.indemnizacionAmount,
                loanCapitalDeduction = preview.loanDeductionAmount,
                loanInterestDeduction = 0.0,
                netPayable = preview.netLiquidationTotal,
                status = PayrollStatus.LIQUIDADO.name,
                approvedByUserId = actor.id,
                createdAt = serverNowMillis
            )
        )

        val loanImpactLabel = if (preview.loanDeductionAmount > 0.01) {
            "Préstamos descontados: -${formatNetCurrency("C$", preview.loanDeductionAmount)} ($loansFullyCancelledCount/$loansTouchedCount cancelado(s))"
        } else {
            "Sin descuento de préstamos"
        }
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = target.tenantId,
                targetUserId = target.id,
                targetUsername = target.username,
                targetFullName = target.fullName,
                targetRole = target.role,
                changeType = HrChangeType.LIQUIDATED.name,
                changesSummary = "Folio $folio • Motivo: ${preview.motive.labelEs} • Fecha Baja: ${HrManagementEngine.displayDateOf(preview.terminationDateMillis, timeZone)} • Neto Liquidado: ${formatNetCurrency("C$", preview.netLiquidationTotal)} • Fondo Liq.: -${formatNetCurrency("C$", paidFromBenefitsFund)} • $loanImpactLabel • Nómina cerrada (${openReceipts.size} pendiente(s) cerrado(s))",
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = target.tenantId,
            action = "HR_CONTRACT_LIQUIDATED",
            entityType = "LIQUIDATION",
            entityId = record.id,
            plainDetails = "Liquidación $folio para ${target.fullName} (Cédula: ${target.idNumber.ifBlank { "N/D" }}). Neto: ${formatNetCurrency("C$", preview.netLiquidationTotal)} • Fondo Liq.: -${formatNetCurrency("C$", paidFromBenefitsFund)} • $loanImpactLabel • Nómina actualizada."
        )
        return Result.success(record)
    }

    suspend fun saveHrPayrollRun(
        actor: UserEntity,
        tenantId: String,
        computation: HrPayrollRunComputation,
        notes: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<HrPayrollRunEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(IllegalStateException("Solo RRHH, Gerencia o Dueño pueden generar nóminas."))
        }
        val cleanStart = computation.startDateKey.trim()
        val cleanEnd = computation.endDateKey.trim()
        val startMs = HrManagementEngine.parseDateKeyToStartMillis(cleanStart, timeZone)
        val endMs = HrManagementEngine.parseDateKeyToEndMillis(cleanEnd, timeZone)
        if (startMs == null || endMs == null || startMs > endMs) {
            return Result.failure(IllegalArgumentException("Intervalo de fechas inválido (use AAAA-MM-DD y verifique que Desde sea menor o igual a Hasta)."))
        }
        if (computation.lines.isEmpty()) {
            return Result.failure(IllegalStateException("No hay usuarios activos de la categoría ${computation.category.labelEs} para generar esta nómina."))
        }

        // Prohibit regenerating any identical or overlapping date interval for the same payroll category
        val existingInCategory = dao.getHrPayrollRunsForTenantAndCategory(tenantId, computation.category.name)
        val overlapping = HrManagementEngine.findOverlappingPayrollRuns(
            category = computation.category,
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            existingRuns = existingInCategory,
            timeZone = timeZone
        )
        if (overlapping.isNotEmpty()) {
            val conflict = overlapping.first()
            return Result.failure(
                IllegalStateException(
                    "Prohibido duplicar fechas: Ya existe una nómina de ${computation.category.labelEs} (${conflict.folioNumber}) que cubre ${conflict.startDateKey} al ${conflict.endDateKey}. Elija un intervalo posterior sin fechas ya pagadas."
                )
            )
        }

        val datePart = HrManagementEngine.dayKeyOf(serverNowMillis, timeZone).replace("-", "")
        val suffix = java.util.UUID.randomUUID().toString().take(4).uppercase()
        val catPrefix = if (computation.category == HrPayrollCategory.OPERATIONAL) "NOM-OP" else "NOM-AD"
        val folio = "$catPrefix-$datePart-$suffix"

        val summary = computation.lines.joinToString("\n") { line ->
            "${line.user.fullName} (${line.user.roleEnum.labelEs}): Neto ${formatNetCurrency("C$", line.netPayable)} | Apartado Liq.: ${formatNetCurrency("C$", line.totalLiquidationReserve)} (Ag ${formatNetCurrency("C$", line.aguinaldoReserve)}, Vac ${formatNetCurrency("C$", line.vacacionesReserve)}, Ind ${formatNetCurrency("C$", line.indemnizacionReserve)})"
        }

        val totalCajaDeduct = HrManagementEngine.roundMoney(
            computation.totalNetPayable + computation.totalLiquidationCajaReserve
        )

        // Register official Caja disbursement record for full traceability
        val expenseId = java.util.UUID.randomUUID().toString()
        val cajaExpense = CashierExpenseEntity(
            id = expenseId,
            tenantId = tenantId,
            cashierId = actor.id,
            cashierName = actor.fullName,
            category = "PAYROLL",
            description = "Nómina ${computation.category.labelEs} (${computation.frequency.labelEs}) $cleanStart al $cleanEnd • Pago: ${formatNetCurrency("C$", computation.totalNetPayable)} + Fondo Liq.: ${formatNetCurrency("C$", computation.totalLiquidationCajaReserve)}",
            invoiceRef = folio,
            amount = totalCajaDeduct,
            currency = CurrencyCode.NIO.name,
            deductedInHandover = true,
            createdAt = serverNowMillis
        )
        dao.insertCashierExpense(cajaExpense)

        val run = HrPayrollRunEntity(
            folioNumber = folio,
            tenantId = tenantId,
            category = computation.category.name,
            frequency = computation.frequency.name,
            periodLabel = computation.periodLabel,
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            employeeCount = computation.lines.size,
            totalGrossEarned = computation.totalGrossEarned,
            totalDeductions = computation.totalDeductions,
            totalNetPayable = computation.totalNetPayable,
            totalAguinaldoReserve = computation.totalAguinaldoReserve,
            totalVacacionesReserve = computation.totalVacacionesReserve,
            totalIndemnizacionReserve = computation.totalIndemnizacionReserve,
            totalLiquidationCajaReserve = computation.totalLiquidationCajaReserve,
            totalCajaDeducted = totalCajaDeduct,
            linkedCashierExpenseId = expenseId,
            notes = notes.trim(),
            breakdownSummary = summary,
            createdByUserId = actor.id,
            createdByName = actor.fullName,
            createdAt = serverNowMillis
        )
        dao.upsertHrPayrollRun(run)

        // Deduct total payroll + statutory liquidation reserve from operating Caja (Capital Banca)
        if (totalCajaDeduct > 0.0) {
            prefs.adjustCapitalBanca(-totalCajaDeduct)
        }
        // Credit segregated statutory reserve into Caja de Prestaciones / Liquidación
        if (computation.totalLiquidationCajaReserve > 0.0) {
            prefs.adjustBenefitsReserve(computation.totalLiquidationCajaReserve)
        }

        // Apply loan deductions from this payroll run to active loans, credit Loan Petty Cash, and log movements
        val activeLoansByUser = allInternalLoans.first()
            .filter { it.tenantId == tenantId && it.isActiveOutstanding }
            .groupBy { it.employeeId }
        computation.lines.filter { it.loanDeduction > 0.005 }.forEach { line ->
            val loan = activeLoansByUser[line.user.id]?.firstOrNull() ?: return@forEach
            val ded = HrManagementEngine.roundMoney(line.loanDeduction)
            val capDed: Double
            val intDed: Double
            val newBal: Double
            if (loan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
                capDed = 0.0
                intDed = ded
                newBal = loan.remainingBalance
            } else {
                intDed = HrManagementEngine.roundMoney(loan.installmentInterest.coerceAtMost(ded))
                capDed = HrManagementEngine.roundMoney((ded - intDed).coerceAtMost(loan.remainingBalance).coerceAtLeast(0.0))
                newBal = HrManagementEngine.roundMoney((loan.remainingBalance - capDed - intDed).coerceAtLeast(0.0))
            }
            dao.updateInternalLoan(
                loan.copy(
                    remainingBalance = if (newBal <= 0.01) 0.0 else newBal,
                    totalCapitalPaid = HrManagementEngine.roundMoney(loan.totalCapitalPaid + capDed),
                    totalInterestPaid = HrManagementEngine.roundMoney(loan.totalInterestPaid + intDed),
                    lastPaymentAt = serverNowMillis
                )
            )
            val pLabel = "${computation.frequency.labelEs}: $cleanStart al $cleanEnd"
            if (capDed > 0.005) {
                val balAfterCap = prefs.adjustLoanFundBalance(capDed)
                dao.insertHrLoanFundMovement(
                    HrLoanFundMovementEntity(
                        folioNumber = folio,
                        tenantId = tenantId,
                        loanId = loan.id,
                        loanFolio = loan.displayFolio,
                        userId = line.user.id,
                        userFullName = line.user.fullName,
                        userRole = line.user.roleEnum.labelEs,
                        movementType = HrLoanFundMovementType.CAPITAL_PAYMENT.name,
                        isInflow = true,
                        amount = capDed,
                        capitalPortion = capDed,
                        interestPortion = 0.0,
                        balanceAfter = balAfterCap,
                        periodLabel = pLabel,
                        notes = "Deducción Nómina ${computation.frequency.labelEs} ($folio)",
                        actorUserId = actor.id,
                        actorName = actor.fullName,
                        createdAt = serverNowMillis
                    )
                )
            }
            if (intDed > 0.005) {
                val balAfterInt = prefs.adjustLoanFundBalance(intDed)
                dao.insertHrLoanFundMovement(
                    HrLoanFundMovementEntity(
                        folioNumber = folio,
                        tenantId = tenantId,
                        loanId = loan.id,
                        loanFolio = loan.displayFolio,
                        userId = line.user.id,
                        userFullName = line.user.fullName,
                        userRole = line.user.roleEnum.labelEs,
                        movementType = HrLoanFundMovementType.INTEREST_PAYMENT.name,
                        isInflow = true,
                        amount = intDed,
                        capitalPortion = 0.0,
                        interestPortion = intDed,
                        balanceAfter = balAfterInt,
                        periodLabel = pLabel,
                        notes = "Interés Nómina ${computation.frequency.labelEs} ($folio)",
                        actorUserId = actor.id,
                        actorName = actor.fullName,
                        createdAt = serverNowMillis + 1L
                    )
                )
            }
        }

        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = "HR_PAYROLL_RUN_GENERATED",
            entityType = "PAYROLL_RUN",
            entityId = run.id,
            plainDetails = "Nómina ${computation.category.labelEs} ${computation.frequency.labelEs} ($folio, $cleanStart al $cleanEnd): ${computation.lines.size} usuarios • Neto: ${formatNetCurrency("C$", computation.totalNetPayable)} • Apartado Fondo Liq.: ${formatNetCurrency("C$", computation.totalLiquidationCajaReserve)} • Deducido de Caja: ${formatNetCurrency("C$", totalCajaDeduct)}."
        )
        return Result.success(run)
    }

    /**
     * Strictly restricted to Management (Gerencia) and Owner (Dueño):
     * Modifies a saved payroll run, validates no date overlap with other runs in the same category,
     * and reconciles both Caja (Capital Banca) and Fondo de Liquidaciones deltas automatically.
     */
    suspend fun updateHrPayrollRunByExecutive(
        actor: UserEntity,
        existingRun: HrPayrollRunEntity,
        newStartDateKey: String,
        newEndDateKey: String,
        newTotalNetPayable: Double,
        newTotalAguinaldoReserve: Double,
        newTotalVacacionesReserve: Double,
        newTotalIndemnizacionReserve: Double,
        newNotes: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<HrPayrollRunEntity> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Restricción de seguridad: Solo Gerencia y Dueño pueden modificar una nómina generada.")
            )
        }
        val cleanStart = newStartDateKey.trim()
        val cleanEnd = newEndDateKey.trim()
        val startMs = HrManagementEngine.parseDateKeyToStartMillis(cleanStart, timeZone)
        val endMs = HrManagementEngine.parseDateKeyToEndMillis(cleanEnd, timeZone)
        if (startMs == null || endMs == null || startMs > endMs) {
            return Result.failure(IllegalArgumentException("Intervalo de fechas inválido (AAAA-MM-DD)."))
        }
        if (newTotalNetPayable < 0.0 || newTotalAguinaldoReserve < 0.0 || newTotalVacacionesReserve < 0.0 || newTotalIndemnizacionReserve < 0.0) {
            return Result.failure(IllegalArgumentException("Los montos no pueden ser negativos."))
        }

        val existingInCategory = dao.getHrPayrollRunsForTenantAndCategory(existingRun.tenantId, existingRun.category)
        val overlapping = HrManagementEngine.findOverlappingPayrollRuns(
            category = existingRun.categoryEnum,
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            existingRuns = existingInCategory,
            timeZone = timeZone,
            excludeRunId = existingRun.id
        )
        if (overlapping.isNotEmpty()) {
            val conflict = overlapping.first()
            return Result.failure(
                IllegalStateException(
                    "Conflicto de fechas: El nuevo rango coincide con la nómina ${conflict.folioNumber} (${conflict.startDateKey} al ${conflict.endDateKey})."
                )
            )
        }

        val roundedNet = HrManagementEngine.roundMoney(newTotalNetPayable)
        val roundedAg = HrManagementEngine.roundMoney(newTotalAguinaldoReserve)
        val roundedVac = HrManagementEngine.roundMoney(newTotalVacacionesReserve)
        val roundedInd = HrManagementEngine.roundMoney(newTotalIndemnizacionReserve)
        val newReserveTotal = HrManagementEngine.roundMoney(roundedAg + roundedVac + roundedInd)
        val newCajaDeducted = HrManagementEngine.roundMoney(roundedNet + newReserveTotal)

        val oldCajaDeducted = existingRun.effectiveTotalCajaDeducted
        val oldReserveTotal = existingRun.totalLiquidationCajaReserve
        val cajaDelta = HrManagementEngine.roundMoney(newCajaDeducted - oldCajaDeducted)
        val reserveDelta = HrManagementEngine.roundMoney(newReserveTotal - oldReserveTotal)

        val updated = existingRun.copy(
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            periodLabel = "Nómina ${existingRun.categoryEnum.labelEs} • ${existingRun.frequencyEnum.labelEs} ($cleanStart al $cleanEnd)",
            totalNetPayable = roundedNet,
            totalAguinaldoReserve = roundedAg,
            totalVacacionesReserve = roundedVac,
            totalIndemnizacionReserve = roundedInd,
            totalLiquidationCajaReserve = newReserveTotal,
            totalCajaDeducted = newCajaDeducted,
            notes = newNotes.trim(),
            updatedByUserId = actor.id,
            updatedByName = actor.fullName,
            updatedAt = serverNowMillis
        )
        dao.upsertHrPayrollRun(updated)

        if (existingRun.linkedCashierExpenseId.isNotBlank()) {
            val linkedExp = dao.getCashierExpenseById(existingRun.linkedCashierExpenseId)
            if (linkedExp != null) {
                dao.insertCashierExpense(
                    linkedExp.copy(
                        amount = newCajaDeducted,
                        description = "Nómina ${updated.categoryEnum.labelEs} (${updated.frequencyEnum.labelEs}) $cleanStart al $cleanEnd [Editada por ${actor.fullName}] • Pago: ${formatNetCurrency("C$", roundedNet)} + Fondo Liq.: ${formatNetCurrency("C$", newReserveTotal)}"
                    )
                )
            }
        }

        if (kotlin.math.abs(cajaDelta) > 0.001) {
            prefs.adjustCapitalBanca(-cajaDelta)
        }
        if (kotlin.math.abs(reserveDelta) > 0.001) {
            prefs.adjustBenefitsReserve(reserveDelta)
        }

        recordAudit(
            actor = actor,
            tenantId = existingRun.tenantId,
            action = "HR_PAYROLL_RUN_MODIFIED",
            entityType = "PAYROLL_RUN",
            entityId = updated.id,
            plainDetails = "Nómina ${updated.folioNumber} modificada por ${actor.fullName} (${actor.roleEnum.labelEs}): Fechas ${existingRun.startDateKey}..${existingRun.endDateKey} -> $cleanStart..$cleanEnd, Neto ${formatNetCurrency("C$", existingRun.totalNetPayable)} -> ${formatNetCurrency("C$", roundedNet)}, Fondo Liq. ${formatNetCurrency("C$", oldReserveTotal)} -> ${formatNetCurrency("C$", newReserveTotal)}."
        )
        return Result.success(updated)
    }

    /**
     * Strictly restricted to Management (Gerencia) and Owner (Dueño):
     * Deletes a saved payroll run, restores deducted cash to Caja (Capital Banca),
     * reverses its Liquidation Fund reserve accrual, deletes the linked Caja expense,
     * and releases the date interval for regeneration.
     */
    suspend fun deleteHrPayrollRunByExecutive(
        actor: UserEntity,
        run: HrPayrollRunEntity,
        reason: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Restricción de seguridad: Solo Gerencia y Dueño pueden eliminar una nómina generada.")
            )
        }

        val cajaToRestore = run.effectiveTotalCajaDeducted
        val reserveToReverse = run.totalLiquidationCajaReserve

        dao.deleteHrPayrollRunById(run.id)
        if (run.linkedCashierExpenseId.isNotBlank()) {
            dao.deleteCashierExpenseById(run.linkedCashierExpenseId)
        }

        if (cajaToRestore > 0.0) {
            prefs.adjustCapitalBanca(cajaToRestore)
        }
        if (reserveToReverse > 0.0) {
            prefs.adjustBenefitsReserve(-reserveToReverse)
        }

        recordAudit(
            actor = actor,
            tenantId = run.tenantId,
            action = "HR_PAYROLL_RUN_DELETED",
            entityType = "PAYROLL_RUN",
            entityId = run.id,
            plainDetails = "Nómina ${run.folioNumber} (${run.categoryEnum.labelEs}, ${run.startDateKey} al ${run.endDateKey}) eliminada por ${actor.fullName} (${actor.roleEnum.labelEs}). Reintegro Caja: +${formatNetCurrency("C$", cajaToRestore)}, Reversa Fondo Liq.: -${formatNetCurrency("C$", reserveToReverse)}. Motivo: ${reason.trim().ifBlank { "Corrección gerencial" }}"
        )
        return Result.success(Unit)
    }

    /**
     * Liquidates Aguinaldo, Vacaciones, or Both up to [cutoffDateKey] and persists the settlement record.
     * The day immediately after [cutoffDateKey] becomes the new starting date for accruing the settled benefit(s).
     */
    suspend fun settleAguinaldoOrVacaciones(
        actor: UserEntity,
        targetUser: UserEntity,
        benefitType: HrBenefitSettlementType,
        cutoffDateKey: String,
        averageMonthlyPay: Double,
        averageDailyPay: Double,
        aguinaldoAmount: Double,
        vacacionesAmount: Double,
        notes: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<HrBenefitSettlementEntity> {
        if (actor.roleEnum != UserRole.HR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Solo RRHH, Gerencia o Dueño pueden liquidar aguinaldo y vacaciones.")
            )
        }
        val cleanCutoffKey = cutoffDateKey.trim()
        val cutoffEndMillis = HrManagementEngine.parseDateKeyToEndMillis(cleanCutoffKey, timeZone)
            ?: return Result.failure(IllegalArgumentException("Fecha de corte inválida (use formato AAAA-MM-DD)."))

        val hireDateKey = HrManagementEngine.dayKeyOf(targetUser.effectiveStartDateMillis, timeZone)
        if (cleanCutoffKey < hireDateKey) {
            return Result.failure(
                IllegalArgumentException("La fecha de corte ($cleanCutoffKey) no puede ser anterior a la fecha de ingreso ($hireDateKey).")
            )
        }

        val existingSettlements = dao.getHrBenefitSettlementsForUser(targetUser.tenantId, targetUser.id)
        val lastAg = existingSettlements.firstOrNull { it.benefitTypeEnum.includesAguinaldo }
        val lastVac = existingSettlements.firstOrNull { it.benefitTypeEnum.includesVacaciones }

        val agStartKey = if (lastAg != null) {
            HrManagementEngine.nextDayKey(lastAg.periodEndDateKey, timeZone)
        } else {
            hireDateKey
        }
        val vacStartKey = if (lastVac != null) {
            HrManagementEngine.nextDayKey(lastVac.periodEndDateKey, timeZone)
        } else {
            hireDateKey
        }

        if (benefitType.includesAguinaldo && cleanCutoffKey < agStartKey) {
            return Result.failure(
                IllegalStateException(
                    "El aguinaldo de ${targetUser.fullName} ya fue liquidado hasta ${lastAg?.periodEndDateKey ?: hireDateKey}. " +
                        "El nuevo período inicia desde $agStartKey."
                )
            )
        }
        if (benefitType.includesVacaciones && cleanCutoffKey < vacStartKey) {
            return Result.failure(
                IllegalStateException(
                    "Las vacaciones de ${targetUser.fullName} ya fueron liquidadas hasta ${lastVac?.periodEndDateKey ?: hireDateKey}. " +
                        "El nuevo período inicia desde $vacStartKey."
                )
            )
        }

        val agDays = if (benefitType.includesAguinaldo) {
            HrManagementEngine.daysBetweenInclusive(agStartKey, cleanCutoffKey, timeZone)
        } else 0
        val vacDays = if (benefitType.includesVacaciones) {
            HrManagementEngine.daysBetweenInclusive(vacStartKey, cleanCutoffKey, timeZone)
        } else 0

        val periodStartKey = when (benefitType) {
            HrBenefitSettlementType.AGUINALDO -> agStartKey
            HrBenefitSettlementType.VACACIONES -> vacStartKey
            HrBenefitSettlementType.BOTH -> minOf(agStartKey, vacStartKey)
        }
        val periodStartMillis = HrManagementEngine.parseDateKeyToStartMillis(periodStartKey, timeZone)
            ?: targetUser.effectiveStartDateMillis
        val daysSettled = when (benefitType) {
            HrBenefitSettlementType.AGUINALDO -> agDays
            HrBenefitSettlementType.VACACIONES -> vacDays
            HrBenefitSettlementType.BOTH -> maxOf(agDays, vacDays)
        }.coerceAtLeast(1)

        val finalAg = if (benefitType.includesAguinaldo) {
            HrManagementEngine.roundMoney(aguinaldoAmount.coerceAtLeast(0.0))
        } else 0.0
        val finalVac = if (benefitType.includesVacaciones) {
            HrManagementEngine.roundMoney(vacacionesAmount.coerceAtLeast(0.0))
        } else 0.0
        val total = HrManagementEngine.roundMoney(finalAg + finalVac)

        val datePart = cleanCutoffKey.replace("-", "")
        val suffix = java.util.UUID.randomUUID().toString().take(4).uppercase()
        val folio = "LIQ-AV-$datePart-$suffix"

        val linkedExpenseId = if (total > 0.0) {
            val expId = java.util.UUID.randomUUID().toString()
            dao.insertCashierExpense(
                CashierExpenseEntity(
                    id = expId,
                    tenantId = targetUser.tenantId,
                    cashierId = actor.id,
                    cashierName = actor.fullName,
                    category = "BENEFITS_LIQUIDATION",
                    description = "Liquidación ${benefitType.labelEs} ($folio) • ${targetUser.fullName} ($periodStartKey al $cleanCutoffKey)",
                    invoiceRef = folio,
                    amount = total,
                    deductedInHandover = true,
                    createdAt = serverNowMillis
                )
            )
            prefs.adjustBenefitsReserve(-total)
            expId
        } else {
            ""
        }

        val entity = HrBenefitSettlementEntity(
            folioNumber = folio,
            tenantId = targetUser.tenantId,
            userId = targetUser.id,
            username = targetUser.username,
            userFullName = targetUser.fullName,
            userRole = targetUser.role,
            benefitType = benefitType.name,
            periodStartDateKey = periodStartKey,
            periodEndDateKey = cleanCutoffKey,
            periodStartMillis = periodStartMillis,
            periodEndMillis = cutoffEndMillis,
            daysSettled = daysSettled,
            averageMonthlyPay = HrManagementEngine.roundMoney(averageMonthlyPay.coerceAtLeast(0.0)),
            averageDailyPay = HrManagementEngine.roundMoney(averageDailyPay.coerceAtLeast(0.0)),
            aguinaldoAmount = finalAg,
            vacacionesAmount = finalVac,
            totalAmount = total,
            notes = notes.trim(),
            linkedCashierExpenseId = linkedExpenseId,
            processedByUserId = actor.id,
            processedByName = actor.fullName,
            processedByRole = actor.roleEnum.labelEs,
            createdAt = serverNowMillis
        )
        dao.insertHrBenefitSettlement(entity)

        val nextStart = HrManagementEngine.nextDayKey(cleanCutoffKey, timeZone)
        val summary = "Folio $folio • ${benefitType.labelEs} ($periodStartKey al $cleanCutoffKey, $daysSettled días) • " +
            "Aguinaldo: ${formatNetCurrency("C$", finalAg)} • Vacaciones: ${formatNetCurrency("C$", finalVac)} • " +
            "Total: ${formatNetCurrency("C$", total)} • Próximo conteo desde: $nextStart"
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = targetUser.tenantId,
                targetUserId = targetUser.id,
                targetUsername = targetUser.username,
                targetFullName = targetUser.fullName,
                targetRole = targetUser.role,
                changeType = HrChangeType.BENEFITS_EDITED.name,
                changesSummary = summary,
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = targetUser.tenantId,
            action = "HR_BENEFIT_SETTLED",
            entityType = "BENEFIT_SETTLEMENT",
            entityId = entity.id,
            plainDetails = "Liquidación ${benefitType.labelEs} ($folio) para ${targetUser.fullName}: $summary"
        )
        return Result.success(entity)
    }

    /**
     * Records a non-worked absence day for an Administrator or Cashier.
     * Strictly restricted to Management / Owner (Gerencia / Dueño) so HR Payroll evaluates it automatically.
     */
    suspend fun recordStaffAbsenceByManagement(
        actor: UserEntity,
        targetUser: UserEntity,
        absenceDateKey: String,
        reason: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<HrStaffAbsenceEntity> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Solo Gerencia o Dueño pueden registrar faltas de Administradores y Caja.")
            )
        }
        if (targetUser.roleEnum != UserRole.ADMINISTRATOR && targetUser.roleEnum != UserRole.CASHIER) {
            return Result.failure(
                IllegalArgumentException("Este registro aplica únicamente para usuarios de tipo Administrador o Caja.")
            )
        }
        val cleanDateKey = absenceDateKey.trim()
        val absenceStartMillis = HrManagementEngine.parseDateKeyToStartMillis(cleanDateKey, timeZone)
            ?: return Result.failure(IllegalArgumentException("Fecha inválida (use formato AAAA-MM-DD)."))

        val existing = dao.getHrStaffAbsenceForDate(targetUser.tenantId, targetUser.id, cleanDateKey)
        if (existing != null) {
            return Result.failure(
                IllegalStateException("Ya existe una falta registrada para ${targetUser.fullName} en la fecha $cleanDateKey.")
            )
        }

        val dailyDeduction = HrManagementEngine.roundMoney(HrManagementEngine.resolveDailyWageEquivalent(targetUser))
        val entity = HrStaffAbsenceEntity(
            tenantId = targetUser.tenantId,
            userId = targetUser.id,
            username = targetUser.username,
            userFullName = targetUser.fullName,
            userRole = targetUser.role,
            absenceDateKey = cleanDateKey,
            absenceDateMillis = absenceStartMillis,
            dailySalaryDeduction = dailyDeduction,
            reason = reason.trim(),
            recordedByUserId = actor.id,
            recordedByName = actor.fullName,
            recordedByRole = actor.roleEnum.labelEs,
            createdAt = serverNowMillis
        )
        dao.insertHrStaffAbsence(entity)

        val summary = "Falta registrada ($cleanDateKey) • ${targetUser.roleEnum.labelEs} • Deducción diaria nómina: ${formatNetCurrency("C$", dailyDeduction)}${if (reason.isNotBlank()) " • Motivo: ${reason.trim()}" else ""}"
        dao.insertHrUserChangeHistory(
            HrUserChangeHistoryEntity(
                tenantId = targetUser.tenantId,
                targetUserId = targetUser.id,
                targetUsername = targetUser.username,
                targetFullName = targetUser.fullName,
                targetRole = targetUser.role,
                changeType = HrChangeType.MODIFIED.name,
                changesSummary = summary,
                actorUserId = actor.id,
                actorName = actor.fullName,
                actorRole = actor.roleEnum.labelEs,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = targetUser.tenantId,
            action = "HR_STAFF_ABSENCE_RECORDED",
            entityType = "STAFF_ABSENCE",
            entityId = entity.id,
            plainDetails = "Falta registrada por ${actor.fullName} para ${targetUser.fullName} (${targetUser.roleEnum.labelEs}) el $cleanDateKey. $summary"
        )
        return Result.success(entity)
    }

    /**
     * Removes a recorded Administrator/Cashier absence (restricted to Management / Owner).
     */
    suspend fun deleteStaffAbsenceByManagement(
        actor: UserEntity,
        absence: HrStaffAbsenceEntity,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (!actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Solo Gerencia o Dueño pueden eliminar faltas registradas.")
            )
        }
        dao.deleteHrStaffAbsenceById(absence.id)
        recordAudit(
            actor = actor,
            tenantId = absence.tenantId,
            action = "HR_STAFF_ABSENCE_DELETED",
            entityType = "STAFF_ABSENCE",
            entityId = absence.id,
            plainDetails = "Falta del ${absence.absenceDateKey} de ${absence.userFullName} (${absence.roleEnum.labelEs}) eliminada por ${actor.fullName}."
        )
        return Result.success(Unit)
    }

    // --- 11. Administrator Nómina: Payment Verification & Seller/Rotator Confirmation Flow ---

    suspend fun sendAdminPayrollVerificationMessage(
        actor: UserEntity,
        employee: UserEntity,
        boothLabel: String,
        frequency: HrPayrollFrequency,
        periodStartDateKey: String,
        periodEndDateKey: String,
        periodLabel: String,
        workedDrawsCount: Int,
        nonWorkedDrawsCount: Int,
        grossSalary: Double,
        holidayBonus: Double,
        nonWorkedDeductions: Double,
        loanDeduction: Double,
        netPayAmount: Double,
        detailBreakdown: String,
        adminMessageNote: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<AdminPayrollVerificationEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                IllegalStateException("Solo el Administrador puede enviar verificaciones de pago de nómina.")
            )
        }
        if (employee.roleEnum != UserRole.SELLER && employee.roleEnum != UserRole.ROTATOR) {
            return Result.failure(
                IllegalArgumentException("Solo se puede enviar verificación de nómina a Vendedores o Rotadores.")
            )
        }
        if (employee.compEnum != CompensationType.FIXED) {
            return Result.failure(
                IllegalArgumentException("El usuario seleccionado no tiene modalidad de Pago Fijo.")
            )
        }
        val roundedNet = HrManagementEngine.roundMoney(netPayAmount.coerceAtLeast(0.0))
        val existing = dao.findAdminPayrollVerificationForPeriod(
            tenantId = actor.tenantId,
            administratorId = actor.id,
            employeeId = employee.id,
            startDateKey = periodStartDateKey,
            endDateKey = periodEndDateKey
        )
        if (existing != null && existing.isDisbursed) {
            return Result.failure(
                IllegalStateException("El pago de ${employee.fullName} para este periodo ya fue confirmado y marcado como Desembolsado.")
            )
        }

        val cleanNote = adminMessageNote.trim()
        val entity = if (existing != null) {
            existing.copy(
                employeeName = employee.fullName,
                employeeUsername = employee.username,
                employeeRole = employee.role,
                boothLabel = boothLabel.ifBlank { existing.boothLabel },
                frequency = frequency.name,
                periodLabel = periodLabel,
                workedDrawsCount = workedDrawsCount,
                nonWorkedDrawsCount = nonWorkedDrawsCount,
                grossSalary = HrManagementEngine.roundMoney(grossSalary),
                holidayBonus = HrManagementEngine.roundMoney(holidayBonus),
                nonWorkedDeductions = HrManagementEngine.roundMoney(nonWorkedDeductions),
                loanDeduction = HrManagementEngine.roundMoney(loanDeduction),
                netPayAmount = roundedNet,
                detailBreakdown = detailBreakdown.trim(),
                adminMessageNote = cleanNote,
                status = AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION.name,
                sellerConfirmationNote = "",
                updatedAt = serverNowMillis
            )
        } else {
            val shortRand = UUID.randomUUID().toString().take(4).uppercase()
            val folio = "VNOM-${periodEndDateKey.replace("-", "")}-$shortRand"
            AdminPayrollVerificationEntity(
                folioNumber = folio,
                tenantId = actor.tenantId,
                administratorId = actor.id,
                administratorName = actor.fullName,
                employeeId = employee.id,
                employeeName = employee.fullName,
                employeeUsername = employee.username,
                employeeRole = employee.role,
                boothLabel = boothLabel,
                frequency = frequency.name,
                periodStartDateKey = periodStartDateKey,
                periodEndDateKey = periodEndDateKey,
                periodLabel = periodLabel,
                workedDrawsCount = workedDrawsCount,
                nonWorkedDrawsCount = nonWorkedDrawsCount,
                grossSalary = HrManagementEngine.roundMoney(grossSalary),
                holidayBonus = HrManagementEngine.roundMoney(holidayBonus),
                nonWorkedDeductions = HrManagementEngine.roundMoney(nonWorkedDeductions),
                loanDeduction = HrManagementEngine.roundMoney(loanDeduction),
                netPayAmount = roundedNet,
                detailBreakdown = detailBreakdown.trim(),
                adminMessageNote = cleanNote,
                status = AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION.name,
                createdAt = serverNowMillis,
                updatedAt = serverNowMillis
            )
        }

        dao.insertAdminPayrollVerification(entity)
        recordAudit(
            actor = actor,
            tenantId = actor.tenantId,
            action = "ADMIN_PAYROLL_VERIFICATION_SENT",
            entityType = "ADMIN_PAYROLL_VERIFICATION",
            entityId = entity.id,
            plainDetails = "Verificación de pago ${entity.folioNumber} enviada a ${employee.fullName} (${employee.roleEnum.labelEs}) • Periodo: $periodLabel • Neto: ${formatNetCurrency("C$", roundedNet)}. Estado: Pendiente por pagar."
        )
        return Result.success(entity)
    }

    suspend fun confirmSellerPayrollVerification(
        actor: UserEntity,
        verificationId: String,
        confirmationNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<AdminPayrollVerificationEntity> {
        val current = dao.getAdminPayrollVerificationById(verificationId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la verificación de pago."))
        if (current.employeeId != actor.id) {
            return Result.failure(
                IllegalStateException("Solo el usuario destinatario puede confirmar su propio pago de nómina.")
            )
        }
        if (current.isDisbursed) {
            return Result.success(current)
        }
        val updated = current.copy(
            status = AdminPayrollVerificationStatus.DISBURSED.name,
            sellerConfirmedAt = serverNowMillis,
            sellerConfirmationNote = confirmationNote.trim(),
            updatedAt = serverNowMillis
        )
        dao.updateAdminPayrollVerification(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "SELLER_PAYROLL_VERIFICATION_CONFIRMED",
            entityType = "ADMIN_PAYROLL_VERIFICATION",
            entityId = updated.id,
            plainDetails = "${actor.fullName} (${actor.roleEnum.labelEs}) confirmó el detalle de pago ${updated.folioNumber} por ${formatNetCurrency("C$", updated.netPayAmount)} (${updated.periodLabel}). Estado actualizado a DESEMBOLSADO en Administrador (${updated.administratorName})."
        )
        return Result.success(updated)
    }

    suspend fun reportSellerPayrollObservation(
        actor: UserEntity,
        verificationId: String,
        observationNote: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<AdminPayrollVerificationEntity> {
        val current = dao.getAdminPayrollVerificationById(verificationId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la verificación de pago."))
        if (current.employeeId != actor.id) {
            return Result.failure(
                IllegalStateException("Solo el usuario destinatario puede reportar observaciones sobre su pago.")
            )
        }
        if (current.isDisbursed) {
            return Result.failure(IllegalStateException("Este pago ya fue confirmado y desembolsado."))
        }
        val cleanObs = observationNote.trim()
        if (cleanObs.isBlank()) {
            return Result.failure(IllegalArgumentException("Describe brevemente la diferencia o observación encontrada."))
        }
        val updated = current.copy(
            status = AdminPayrollVerificationStatus.OBSERVATION_REPORTED.name,
            sellerConfirmationNote = cleanObs,
            updatedAt = serverNowMillis
        )
        dao.updateAdminPayrollVerification(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "SELLER_PAYROLL_VERIFICATION_OBSERVED",
            entityType = "ADMIN_PAYROLL_VERIFICATION",
            entityId = updated.id,
            plainDetails = "${actor.fullName} reportó observación en verificación de pago ${updated.folioNumber}: \"$cleanObs\". Permanece en estado Pendiente por pagar."
        )
        return Result.success(updated)
    }

    // =========================================================================
    // CAJA DEPARTMENT -> ADMINISTRATOR BILLING & DUAL VERIFICATION LIFECYCLE
    // =========================================================================

    suspend fun generateCajaAdminInvoice(
        actor: UserEntity,
        tenantId: String,
        overview: CajaAdminOverview,
        includeReclaimedPrizes: Boolean,
        includeAdminLoan: Boolean,
        sendImmediately: Boolean,
        cajaAdjustment: Double = 0.0,
        cajaNotes: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaAdminInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden generar facturas de cobro a Administradores."))
        }
        if (overview.activeOpenCajaInvoice != null) {
            return Result.failure(
                IllegalStateException("Ya existe una factura abierta (${overview.activeOpenCajaInvoice.invoiceFolio}) para ${overview.admin.fullName}. Confírmela o elimínela antes de crear otra.")
            )
        }
        if (!overview.hasBillablePendingCash && kotlin.math.abs(cajaAdjustment) <= 0.005) {
            return Result.failure(
                IllegalStateException("No hay sorteos cobrados pendientes, premios retenidos ni cuotas vencidas por facturar a ${overview.admin.fullName}.")
            )
        }

        val reclaimedIncludedAmt = if (includeReclaimedPrizes) overview.reclaimedPrizesTotalAmount else 0.0
        val reclaimedIds = if (includeReclaimedPrizes) overview.reclaimedPrizesHeldByAdmin.map { it.id } else emptyList()
        val dueLoan = overview.dueAdminLoanSummary
        val loanDeductedAmt = if (includeAdminLoan && dueLoan != null) dueLoan.amount else 0.0
        val finalTotal = overview.computeFinalTotalRequired(
            includeReclaimedPrizes = includeReclaimedPrizes,
            includeAdminLoan = includeAdminLoan,
            cajaAdjustment = cajaAdjustment
        )
        val folio = CajaAdminCollectionEngine.generateFolio(serverNowMillis, timeZone)
        val initialStatus = if (sendImmediately) {
            CajaAdminInvoiceStatus.SENT_TO_ADMIN.name
        } else {
            CajaAdminInvoiceStatus.GENERATED_PENDING_SEND.name
        }
        val sig = SecurityConstants.sha256Hex(
            "$folio|${overview.admin.id}|${actor.id}|$finalTotal|$serverNowMillis"
        ).take(16).uppercase()

        val entity = CajaAdminInvoiceEntity(
            invoiceFolio = folio,
            tenantId = tenantId,
            adminId = overview.admin.id,
            adminName = overview.admin.fullName,
            adminUsername = overview.admin.username,
            adminCompensationType = overview.admin.compensationType,
            adminCommissionPct = overview.adminCommissionPct,
            adminOperationalExpensePct = overview.operationalExpensePct,
            boothsCount = overview.boothsCount,
            commissionSellersCount = overview.commissionSellersCount,
            fixedSellersCount = overview.fixedSellersCount,
            includedCollectionInvoiceIdsCsv = overview.pendingCollectionInvoices.joinToString(",") { it.id },
            includedCollectionInvoiceFoliosCsv = overview.pendingCollectionInvoices.joinToString(", ") { it.invoiceFolio },
            includedDrawsCount = overview.collectedDrawsCount,
            collectedSalesTotal = overview.collectedSalesTotal,
            collectedPrizesTotal = overview.collectedPrizesTotal,
            adminSalesCommissionAmount = overview.adminCommissionAmount,
            commissionSellersTotalAmount = overview.commissionSellersTotalAmount,
            operationalExpenseCommissionAmount = overview.operationalExpenseCommissionAmount,
            operationalExpenseDiscountsTotal = overview.pendingInvoicesOperationalDiscountsTotal,
            fixedSalarySellerDiscountsTotal = overview.fixedSalarySellerDiscountsTotal,
            includeReclaimedPrizes = includeReclaimedPrizes,
            includedReclaimedPrizeIdsCsv = reclaimedIds.joinToString(","),
            includedReclaimedPrizesCount = reclaimedIds.size,
            reclaimedPrizesAvailableAmount = overview.reclaimedPrizesTotalAmount,
            reclaimedPrizesIncludedAmount = reclaimedIncludedAmt,
            includeAdminLoanDeduction = includeAdminLoan && dueLoan != null,
            includedAdminLoanId = if (includeAdminLoan && dueLoan != null) dueLoan.loan.id else "",
            includedAdminLoanFolio = if (includeAdminLoan && dueLoan != null) dueLoan.loan.displayFolio else "",
            includedAdminLoanInstallmentNumber = if (includeAdminLoan && dueLoan != null) dueLoan.installmentNumber else 0,
            adminLoanDueAmount = dueLoan?.amount ?: 0.0,
            adminLoanDeductedAmount = loanDeductedAmt,
            adminLoanDeductionDetail = if (includeAdminLoan && dueLoan != null) dueLoan.detailSummary else "",
            uncollectedFinishedDrawsBalance = overview.uncollectedFinishedBalance,
            activeDrawsSalesTotal = overview.activeDrawsSalesTotal,
            baseNetRequiredByCaja = overview.baseNetToCajaWithoutReclaimedOrLoan,
            cajaAdjustmentAmount = CajaAdminCollectionEngine.roundMoney(cajaAdjustment),
            finalTotalRequiredByCaja = finalTotal,
            status = initialStatus,
            createdByUserId = actor.id,
            createdByName = actor.fullName,
            createdByRole = actor.role,
            cajaNotes = cajaNotes.trim(),
            sentToAdminAt = if (sendImmediately) serverNowMillis else null,
            sentToAdminByName = if (sendImmediately) actor.fullName else "",
            digitalSignatureHash = sig,
            createdAt = serverNowMillis,
            updatedAt = serverNowMillis
        )
        dao.insertCajaAdminInvoice(entity)
        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = if (sendImmediately) "CAJA_ADMIN_INVOICE_CREATED_AND_SENT" else "CAJA_ADMIN_INVOICE_CREATED",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = entity.id,
            plainDetails = "Factura ${entity.invoiceFolio} generada para Admin ${entity.adminName} (${if (entity.isCommissionAdmin) "Comisión" else "Pago Fijo"}). Total requerido: ${formatNetCurrency("C$", entity.finalTotalRequiredByCaja)}."
        )
        return Result.success(entity)
    }

    suspend fun sendCajaAdminInvoiceToAdmin(
        actor: UserEntity,
        invoiceId: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CajaAdminInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden enviar la factura al Administrador."))
        }
        val current = dao.getCajaAdminInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja."))
        if (current.isConfirmedPaid) {
            return Result.failure(IllegalStateException("Esta factura ya fue confirmada y cancelada en Caja."))
        }
        val updated = current.copy(
            status = CajaAdminInvoiceStatus.SENT_TO_ADMIN.name,
            sentToAdminAt = serverNowMillis,
            sentToAdminByName = actor.fullName,
            updatedAt = serverNowMillis
        )
        dao.updateCajaAdminInvoice(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_ADMIN_INVOICE_SENT",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = updated.id,
            plainDetails = "Factura ${updated.invoiceFolio} enviada al Administrador ${updated.adminName} para validación de información."
        )
        return Result.success(updated)
    }

    suspend fun deleteCajaAdminInvoice(
        actor: UserEntity,
        invoiceId: String,
        reason: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CajaAdminInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden eliminar una factura generada."))
        }
        val current = dao.getCajaAdminInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura a eliminar."))
        if (current.isConfirmedPaid) {
            return Result.failure(IllegalStateException("No se puede eliminar una factura ya cancelada y confirmada en Caja."))
        }
        if (current.isDeleted) {
            return Result.failure(IllegalStateException("Esta factura ya fue eliminada anteriormente."))
        }
        val cleanReason = reason.trim().ifBlank { "Eliminación solicitada por Caja" }
        val updated = current.copy(
            status = CajaAdminInvoiceStatus.DELETED.name,
            cajaConfirmedByUserId = actor.id,
            cajaConfirmedByName = actor.fullName,
            cajaConfirmationNote = "Eliminada por ${actor.fullName}. Motivo: $cleanReason",
            updatedAt = serverNowMillis
        )
        dao.updateCajaAdminInvoice(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_ADMIN_INVOICE_DELETED",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = updated.id,
            plainDetails = "Factura ${updated.invoiceFolio} de Admin ${updated.adminName} eliminada por ${actor.fullName}. Motivo: $cleanReason."
        )
        return Result.success(updated)
    }

    suspend fun adminValidateCajaInvoice(
        actor: UserEntity,
        invoiceId: String,
        validationNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CajaAdminInvoiceEntity> {
        val current = dao.getCajaAdminInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja."))
        if (actor.roleEnum != UserRole.ADMINISTRATOR || actor.id != current.adminId) {
            return Result.failure(SecurityException("Solo el Administrador titular de esta factura puede validarla."))
        }
        if (current.isConfirmedPaid) {
            return Result.failure(IllegalStateException("Esta factura ya fue confirmada en Caja."))
        }
        val updated = current.copy(
            status = CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA.name,
            adminValidatedAt = serverNowMillis,
            adminValidatedByUserId = actor.id,
            adminValidatedByName = actor.fullName,
            adminValidationNote = validationNote.trim().ifBlank { "Información validada conforme por el Administrador." },
            updatedAt = serverNowMillis
        )
        dao.updateCajaAdminInvoice(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_ADMIN_INVOICE_ADMIN_VALIDATED",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = updated.id,
            plainDetails = "Administrador ${actor.fullName} validó la factura ${updated.invoiceFolio} (${formatNetCurrency("C$", updated.finalTotalRequiredByCaja)}) para recepción en Caja."
        )
        return Result.success(updated)
    }

    suspend fun adminMarkCajaInvoiceDiscountChangePending(
        actor: UserEntity,
        invoiceId: String,
        addedDiscountsSummary: String,
        addedTotal: Double,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CajaAdminInvoiceEntity> {
        val current = dao.getCajaAdminInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja."))
        if (actor.roleEnum != UserRole.ADMINISTRATOR || actor.id != current.adminId) {
            return Result.failure(SecurityException("Solo el Administrador titular puede solicitar cambios de descuento en esta factura."))
        }
        if (actor.compEnum != CompensationType.FIXED || current.adminCompEnum != CompensationType.FIXED) {
            return Result.failure(SecurityException("Los Administradores por comisión no pueden agregar descuentos a una factura generada."))
        }
        if (current.isConfirmedPaid || current.isDeleted) {
            return Result.failure(IllegalStateException("Esta factura ya no acepta cambios de descuento."))
        }
        val cleanSummary = addedDiscountsSummary.trim().ifBlank { "Descuento(s) por ${formatNetCurrency("C$", addedTotal)}" }
        val updated = current.copy(
            status = CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA.name,
            adminValidationNote = "Solicitud de descuento enviada a Caja: $cleanSummary (-${formatNetCurrency("C$", addedTotal)})",
            updatedAt = serverNowMillis
        )
        dao.updateCajaAdminInvoice(updated)
        dao.insertFraudAlert(
            FraudAnomalyAlertEntity(
                tenantId = current.tenantId,
                boothId = "CAJA",
                sellerId = current.adminId,
                severity = "HIGH",
                category = CajaAdminCollectionEngine.ALERT_CATEGORY_INVOICE_DISCOUNT_CHANGE,
                message = "PRIORIDAD • CAMBIO DE DESCUENTO EN FACTURA ${updated.invoiceFolio} | Admin: ${actor.fullName} agregó descuento(s) (-${formatNetCurrency("C$", addedTotal)}): $cleanSummary. Verificar y reenviar factura actualizada.",
                isResolved = false,
                createdAt = serverNowMillis
            )
        )
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_ADMIN_INVOICE_DISCOUNT_CHANGE_SENT",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = updated.id,
            plainDetails = "Administrador ${actor.fullName} agregó descuento(s) (-${formatNetCurrency("C$", addedTotal)}) a la factura ${updated.invoiceFolio} y la envió a Caja para verificación antes de pagar."
        )
        return Result.success(updated)
    }

    suspend fun cajaResendUpdatedInvoiceAfterDiscountReview(
        actor: UserEntity,
        invoiceId: String,
        approvedExtraDiscountsTotal: Double,
        reviewNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CajaAdminInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden verificar cambios y reenviar la factura."))
        }
        val current = dao.getCajaAdminInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja."))
        if (current.isConfirmedPaid || current.isDeleted) {
            return Result.failure(IllegalStateException("Esta factura ya no se puede reenviar."))
        }
        // Recalculate total using approved discounts linked directly to this CajaAdminInvoiceEntity
        val linkedApproved = dao.getCollectionInvoiceDiscountsByInvoice(current.id)
            .filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED }
            .sumOf { it.amount }
        val finalApprovedExtra = CajaAdminCollectionEngine.roundMoney(
            if (linkedApproved > 0.005) linkedApproved else approvedExtraDiscountsTotal
        )
        val reclaimedPart = if (current.includeReclaimedPrizes) current.reclaimedPrizesIncludedAmount else 0.0
        val loanPart = if (current.includeAdminLoanDeduction) current.adminLoanDeductedAmount else 0.0
        val newAdj = CajaAdminCollectionEngine.roundMoney(-finalApprovedExtra)
        val newFinal = CajaAdminCollectionEngine.roundMoney(
            (current.baseNetRequiredByCaja + reclaimedPart + loanPart + newAdj).coerceAtLeast(0.0)
        )
        val note = reviewNote.trim().ifBlank {
            if (finalApprovedExtra > 0.005) {
                "Cambios de descuento verificados (-${formatNetCurrency("C$", finalApprovedExtra)}). Factura reenviada para pago."
            } else {
                "Factura verificada sin descuentos adicionales aprobados y reenviada para pago."
            }
        }
        val updated = current.copy(
            status = CajaAdminInvoiceStatus.SENT_TO_ADMIN.name,
            cajaAdjustmentAmount = newAdj,
            finalTotalRequiredByCaja = newFinal,
            cajaNotes = note,
            sentToAdminAt = serverNowMillis,
            sentToAdminByName = actor.fullName,
            adminValidatedAt = null,
            updatedAt = serverNowMillis
        )
        dao.updateCajaAdminInvoice(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_ADMIN_INVOICE_RESENT_WITH_DISCOUNTS",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = updated.id,
            plainDetails = "Caja (${actor.fullName}) verificó descuentos (-${formatNetCurrency("C$", finalApprovedExtra)}) en la factura ${updated.invoiceFolio} y la reenvió al Admin ${updated.adminName}. Nuevo total: ${formatNetCurrency("C$", newFinal)}."
        )
        return Result.success(updated)
    }

    suspend fun finalizeCajaAdminInvoiceRecord(
        actor: UserEntity,
        invoiceId: String,
        confirmationNote: String,
        linkedHandoverId: String,
        serverNowMillis: Long,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaAdminInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden confirmar el recibo en Caja."))
        }
        val current = dao.getCajaAdminInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja."))
        if (current.isConfirmedPaid) {
            return Result.failure(IllegalStateException("Esta factura ya fue confirmada anteriormente."))
        }

        // Apply active Administrator loan installment deduction if included
        if (current.includeAdminLoanDeduction && current.includedAdminLoanId.isNotBlank() && current.adminLoanDeductedAmount > 0.005) {
            val loan = dao.observeAllInternalLoans().first().firstOrNull { it.id == current.includedAdminLoanId }
            if (loan != null && loan.statusEnum == ApprovalStatus.APPROVED && loan.remainingBalance > 0.01) {
                recordLoanPayment(
                    actor = actor,
                    loan = loan,
                    paymentKind = LoanPaymentKind.PERIODIC_INSTALLMENT,
                    periodLabel = "Factura Caja ${current.invoiceFolio}",
                    notes = "Deducción automática en factura de cobro Caja ${current.invoiceFolio} (${current.adminLoanDeductionDetail})",
                    serverNowMillis = serverNowMillis,
                    timeZone = timeZone,
                    allowAdminCollectionDeduction = true
                )
            }
        }

        val updated = current.copy(
            status = CajaAdminInvoiceStatus.PAID_CONFIRMED.name,
            cajaConfirmedAt = serverNowMillis,
            cajaConfirmedByUserId = actor.id,
            cajaConfirmedByName = actor.fullName,
            cajaConfirmationNote = confirmationNote.trim().ifBlank { "Dinero recibido y verificado conforme en Caja." },
            linkedHandoverId = linkedHandoverId,
            updatedAt = serverNowMillis
        )
        dao.updateCajaAdminInvoice(updated)
        // Mark approved direct admin discounts included up to this invoice creation as settled in this paid invoice
        val directDiscounts = dao.getCollectionInvoiceDiscountsByInvoice(
            CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_INVOICE_ID
        ).filter { disc ->
            disc.adminId == current.adminId &&
                disc.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED &&
                disc.discountDateMillis <= current.createdAt
        }
        if (directDiscounts.isNotEmpty()) {
            dao.upsertCollectionInvoiceDiscounts(
                directDiscounts.map { disc ->
                    disc.copy(
                        invoiceId = updated.id,
                        invoiceFolio = updated.invoiceFolio
                    )
                }
            )
        }
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_ADMIN_INVOICE_CONFIRMED_PAID",
            entityType = "CAJA_ADMIN_INVOICE",
            entityId = updated.id,
            plainDetails = "Factura ${updated.invoiceFolio} de Admin ${updated.adminName} confirmada y cancelada en Caja por ${actor.fullName}. Total recibido: ${formatNetCurrency("C$", updated.finalTotalRequiredByCaja)}."
        )
        return Result.success(updated)
    }

    // =========================================================================
    // CAJA INITIAL FUNDING FROM MANAGEMENT (INVOICE, VALIDATION & RECEIPT)
    // =========================================================================

    suspend fun createCajaInitialFundingInvoice(
        actor: UserEntity,
        tenantId: String,
        manager: UserEntity,
        amount: Double,
        concept: String,
        deliveryMethod: String,
        issuerNotes: String,
        validateImmediately: Boolean = false,
        serverNowMillis: Long,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaInitialFundingInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden registrar fondeos de Caja Inicial."))
        }
        val cleanAmount = CajaInitialFundingEngine.roundMoney(amount)
        if (cleanAmount <= 0.0) {
            return Result.failure(IllegalArgumentException("Ingrese un monto mayor a C$ 0.00 para Caja Inicial."))
        }
        val cleanConcept = concept.trim().ifBlank { "Fondeo de Caja Inicial — Operaciones" }
        val cleanMethod = deliveryMethod.trim().ifBlank { "Efectivo (C$)" }
        val dateKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
        val invoiceFolio = CajaInitialFundingEngine.generateInvoiceFolio(serverNowMillis, timeZone)
        val sigSeed = "$invoiceFolio|${manager.id}|$cleanAmount|$serverNowMillis"
        val digitalSig = SecurityConstants.sha256Hex(sigSeed)

        val entity = CajaInitialFundingInvoiceEntity(
            invoiceFolio = invoiceFolio,
            receiptFolio = "",
            tenantId = tenantId,
            fundingDateKey = dateKey,
            amount = cleanAmount,
            concept = cleanConcept,
            deliveryMethod = cleanMethod,
            managerUserId = manager.id,
            managerName = manager.fullName,
            managerRole = manager.role,
            createdByUserId = actor.id,
            createdByName = actor.fullName,
            createdByRole = actor.role,
            issuerNotes = issuerNotes.trim(),
            status = CajaInitialFundingStatus.PENDING_VALIDATION.name,
            digitalSignatureHash = digitalSig,
            createdAt = serverNowMillis,
            updatedAt = serverNowMillis
        )
        dao.insertCajaInitialFundingInvoice(entity)
        recordAudit(
            actor = actor,
            tenantId = tenantId,
            action = "CAJA_INITIAL_FUNDING_INVOICE_CREATED",
            entityType = "CAJA_INITIAL_FUNDING",
            entityId = entity.id,
            plainDetails = "Factura Caja Inicial ${entity.invoiceFolio} emitida por ${actor.fullName} (Gerente: ${manager.fullName}) por ${formatNetCurrency("C$", cleanAmount)} — $cleanConcept."
        )

        return if (validateImmediately) {
            validateCajaInitialFundingInvoice(
                actor = actor,
                invoiceId = entity.id,
                validationNote = "Validado y recibido en Caja al emitir la factura.",
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        } else {
            Result.success(entity)
        }
    }

    suspend fun validateCajaInitialFundingInvoice(
        actor: UserEntity,
        invoiceId: String,
        validationNote: String,
        serverNowMillis: Long,
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): Result<CajaInitialFundingInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden validar facturas de Caja Inicial."))
        }
        val current = dao.getCajaInitialFundingInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja Inicial."))
        if (current.isValidatedConfirmed) {
            return Result.failure(IllegalStateException("Esta factura ya fue validada y acreditada en Caja."))
        }
        if (current.isCancelled) {
            return Result.failure(IllegalStateException("No se puede validar una factura anulada."))
        }

        val currentPrefs = prefs.preferencesFlow.first()
        val prevBalance = CajaInitialFundingEngine.roundMoney(currentPrefs.capitalBancaBalance)
        val newBalance = CajaInitialFundingEngine.roundMoney(prevBalance + current.amount)
        prefs.adjustCapitalBanca(current.amount)

        val receiptFolio = CajaInitialFundingEngine.generateReceiptFolio(serverNowMillis, timeZone)
        val updatedSig = SecurityConstants.sha256Hex("${current.invoiceFolio}|$receiptFolio|${actor.id}|$newBalance|$serverNowMillis")
        val updated = current.copy(
            receiptFolio = receiptFolio,
            status = CajaInitialFundingStatus.VALIDATED_CONFIRMED.name,
            validatedAt = serverNowMillis,
            validatedByUserId = actor.id,
            validatedByName = actor.fullName,
            validatedByRole = actor.role,
            validationNote = validationNote.trim().ifBlank { "Efectivo contado y recibido conforme para Caja Inicial." },
            previousCajaBalance = prevBalance,
            newCajaBalance = newBalance,
            digitalSignatureHash = updatedSig,
            updatedAt = serverNowMillis
        )
        dao.updateCajaInitialFundingInvoice(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_INITIAL_FUNDING_VALIDATED_RECEIVED",
            entityType = "CAJA_INITIAL_FUNDING",
            entityId = updated.id,
            plainDetails = "Factura ${updated.invoiceFolio} validada (Recibo ${updated.receiptFolio}) por ${actor.fullName}. Ingreso a Caja Inicial: +${formatNetCurrency("C$", updated.amount)} (Gerente: ${updated.managerName}). Saldo Caja: ${formatNetCurrency("C$", prevBalance)} → ${formatNetCurrency("C$", newBalance)}."
        )
        return Result.success(updated)
    }

    suspend fun cancelCajaInitialFundingInvoice(
        actor: UserEntity,
        invoiceId: String,
        reason: String,
        serverNowMillis: Long
    ): Result<CajaInitialFundingInvoiceEntity> {
        if (actor.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
            return Result.failure(SecurityException("Solo Caja, Gerencia o Dueño pueden anular facturas pendientes de Caja Inicial."))
        }
        val current = dao.getCajaInitialFundingInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("No se encontró la factura de Caja Inicial."))
        if (!current.isPendingValidation) {
            return Result.failure(IllegalStateException("Solo se pueden anular facturas que aún están pendientes de validación."))
        }
        val updated = current.copy(
            status = CajaInitialFundingStatus.CANCELLED.name,
            cancelledAt = serverNowMillis,
            cancelledByName = actor.fullName,
            cancellationReason = reason.trim().ifBlank { "Anulada antes de validación en Caja." },
            updatedAt = serverNowMillis
        )
        dao.updateCajaInitialFundingInvoice(updated)
        recordAudit(
            actor = actor,
            tenantId = current.tenantId,
            action = "CAJA_INITIAL_FUNDING_CANCELLED",
            entityType = "CAJA_INITIAL_FUNDING",
            entityId = updated.id,
            plainDetails = "Factura Caja Inicial ${updated.invoiceFolio} anulada por ${actor.fullName}. Motivo: ${updated.cancellationReason}"
        )
        return Result.success(updated)
    }
}




